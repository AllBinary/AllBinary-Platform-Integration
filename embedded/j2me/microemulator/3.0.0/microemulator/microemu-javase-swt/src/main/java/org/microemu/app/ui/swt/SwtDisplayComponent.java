/*
 *  MicroEmulator
 *  Copyright (C) 2001-2003 Bartek Teodorczyk <barteo@barteo.net>
 *
 *  It is licensed under the following two licenses as alternatives:
 *    1. GNU Lesser General Public License (the "LGPL") version 2.1 or any newer version
 *    2. Apache License (the "AL") Version 2.0
 *
 *  You may not use this file except in compliance with at least one of
 *  the above two licenses.
 *
 *  You may obtain a copy of the LGPL at
 *      http://www.gnu.org/licenses/old-licenses/lgpl-2.1.txt
 *
 *  You may obtain a copy of the AL at
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the LGPL or the AL for the specific language governing permissions and
 *  limitations.
 */
package org.microemu.app.ui.swt;

import javax.microedition.lcdui.Displayable;

import org.allbinary.graphics.displayable.DisplayInfoSingleton;
import org.allbinary.graphics.threed.SWTJOGLProcessor;
import org.allbinary.logic.communication.log.PreLogUtil;
import org.allbinary.string.CommonStrings;
import org.allbinary.thread.ARunnable;
import org.eclipse.swt.events.DisposeEvent;
import org.eclipse.swt.events.DisposeListener;
import org.eclipse.swt.widgets.Canvas;
import org.eclipse.swt.widgets.Display;
import org.microemu.DisplayAccess;
import org.microemu.DisplayComponent;
import org.microemu.MIDletAccess;
import org.microemu.MIDletBridge;
import org.microemu.app.ui.DisplayRepaintListener;
import org.microemu.device.Device;
import org.microemu.device.DeviceFactory;
import org.microemu.device.swt.SwtDeviceDisplay;
import org.microemu.device.swt.SwtDisplayGraphics;
import org.microemu.device.swt.SwtMutableImage;

public class SwtDisplayComponent implements DisplayComponent {
    private final Canvas deviceCanvas;
    private final Display display;
    private volatile SwtMutableImage displayImage;
    private Displayable renderedDisplayable;
    private DisplayRepaintListener displayRepaintListener;

    SwtDisplayComponent(Canvas deviceCanvas) {
        this.deviceCanvas = deviceCanvas;
        this.display = deviceCanvas.getDisplay();
        deviceCanvas.addDisposeListener(new DisposeListener() {
            public void widgetDisposed(DisposeEvent event) {
                disposeFrameImagesNotInUse();
                replaceFrame(null, null);
            }
        });
    }

    public void addDisplayRepaintListener(DisplayRepaintListener listener) {
        this.displayRepaintListener = listener;
    }

    public void removeDisplayRepaintListener(DisplayRepaintListener listener) {
        if (this.displayRepaintListener == listener) this.displayRepaintListener = null;
    }

    public SwtMutableImage getDisplayImage() {
        return this.displayImage;
    }

    // Paint callbacks can hold GTK's native lock. Publish and retire frames on
    // that same UI thread so paint never waits on a rendering thread's monitor.
    private void replaceFrame(SwtMutableImage next, Displayable current) {
        final SwtMutableImage previous = this.displayImage;
        this.renderedDisplayable = current;
        this.displayImage = next;
        if (previous != null) previous.image.dispose();
    }

    //AllBinary: two frame images are reused and made again only when the size changes. A frame is drawn into the
    //image that is not shown and then published on the UI thread, so paint never reads the image being drawn.
    //A repaintRequest made while another thread is drawing a frame uses its own image like before.
    private final Object frameLock = new Object();
    private boolean frameInProgress;
    private final SwtMutableImage[] frameImageArray = new SwtMutableImage[2];
    //The graphics of each frame image, kept as long as the image and reset for every frame
    private final SwtDisplayGraphics[] frameGraphicsArray = new SwtDisplayGraphics[2];
    private final int[] frameWidthArray = new int[2];
    private final int[] frameHeightArray = new int[2];
    private int frameIndex;
    //A frame image replaced after a size change, disposed on the UI thread when the next frame is published
    private SwtMutableImage retiredImage;
    private SwtDisplayGraphics retiredGraphics;
    private int displayWidth;
    private int displayHeight;
    private final PublishFrameRunnable publishFrameRunnable = new PublishFrameRunnable();

    private class PublishFrameRunnable extends ARunnable {
        private SwtMutableImage image;
        private Displayable current;
        private int width;
        private int height;

        public void run() {
            final SwtMutableImage image = this.image;
            final Displayable current = this.current;
            this.image = null;
            this.current = null;
            final SwtMutableImage retired = retiredImage;
            retiredImage = null;
            if (retired != null) {
                retiredGraphics.g.dispose();
                retiredGraphics = null;
                retired.image.dispose();
            }
            if (deviceCanvas.isDisposed()) {
                disposeFrameImages();
                return;
            }
            publishFrame(image, current, this.width, this.height);
            deviceCanvas.redraw();
        }
    }

    //The canvas is disposed: when a frame is being drawn its PublishFrameRunnable disposes the frame images
    private void disposeFrameImagesNotInUse() {
        synchronized (this.frameLock) {
            if (!this.frameInProgress) this.disposeFrameImages();
        }
    }

    //Called on the UI thread when the canvas is disposed and no frame is being drawn
    private void disposeFrameImages() {
        for (int index = 0; index < 2; index++) {
            final SwtMutableImage image = this.frameImageArray[index];
            if (image != null) {
                this.frameGraphicsArray[index].g.dispose();
                this.frameGraphicsArray[index] = null;
                image.image.dispose();
                this.frameImageArray[index] = null;
            }
        }
    }

    private boolean isFrameImage(SwtMutableImage image) {
        return image == this.frameImageArray[0] || image == this.frameImageArray[1];
    }

    private void publishFrame(SwtMutableImage next, Displayable current, int width, int height) {
        final SwtMutableImage previous = this.displayImage;
        this.renderedDisplayable = current;
        this.displayWidth = width;
        this.displayHeight = height;
        this.displayImage = next;
        if (previous != null && previous != next && !this.isFrameImage(previous)) previous.image.dispose();
    }

    public void paint(SwtGraphics gc) {
        this.paintFrame(gc);
    }

    //AllBinary: returns true when only the published frame image was drawn, so the graphics state of gc is unchanged
    //and the caller may keep gc for the next paint. False when the displayable painted itself onto gc.
    public boolean paintFrame(SwtGraphics gc) {
        final Device device = DeviceFactory.getDevice();
        if (device == null) return true;
        final SwtDeviceDisplay screen = (SwtDeviceDisplay) device.getDeviceDisplay();
        final DisplayInfoSingleton info = DisplayInfoSingleton.getInstance();
        final int width = info.getLastWidth();
        final int height = info.getLastHeight();
        if (width <= 0 || height <= 0) return true;

        final SwtMutableImage frame = this.displayImage;
        if (frame != null && this.displayWidth == width && this.displayHeight == height) {
            final MIDletAccess midlet = MIDletBridge.getMIDletAccess();
            final DisplayAccess access = midlet == null ? null : midlet.getDisplayAccess();
            if (access != null && access.getCurrent() == this.renderedDisplayable) {
                this.drawFrame(gc, frame, width, height, screen);
                return true;
            }
        }

        if (SWTJOGLProcessor.getInstance().isJOGL()) {
            // JOGL publishes no frames.
            screen.paintDisplayable(gc, 0, 0, width, height);
            if (!screen.isFullScreenMode()) screen.paintControls(gc);
            return false;
        }

        // First exposure, resize or a display change can precede the next frame.
        //AllBinary: the displayable is never painted here, on the UI thread. It can wait for a lock of a thread that is
        //itself waiting for the UI thread (syncExec), and then both wait forever. The last frame is shown until the
        //new one is published, which redraws the canvas.
        if (frame != null) this.drawFrame(gc, frame, this.displayWidth, this.displayHeight, screen);
        this.requestFrame();
        return true;
    }

    private void drawFrame(SwtGraphics gc, SwtMutableImage frame, int width, int height, SwtDeviceDisplay screen) {
        final int fullWidth = screen.getFullWidth();
        final int fullHeight = screen.getFullHeight();
        if (width == fullWidth && height == fullHeight) {
            gc.drawImage(frame.image, 0, 0);
        } else if (fullWidth > 0 && fullHeight > 0) {
            gc.drawImage(frame.image, 0, 0, width, height, 0, 0, fullWidth, fullHeight);
        }
    }

    //AllBinary: both are guarded by frameLock, which is never held while a frame is drawn or published.
    //A requested frame that no thread has started to draw yet
    private boolean frameRequested;
    //Only one thread draws the requested frames, so requests never paint the displayable at the same time
    private boolean frameThreadRunning;

    //Called on the UI thread. The frame is drawn by another thread, so the UI thread waits for nothing.
    private void requestFrame() {
        synchronized (this.frameLock) {
            this.frameRequested = true;
            if (this.frameThreadRunning) return;
            this.frameThreadRunning = true;
        }
        new Thread(new ARunnable() {
            public void run() {
                while (startRequestedFrame()) {
                    try {
                        final DisplayInfoSingleton info = DisplayInfoSingleton.getInstance();
                        repaintRequest(0, 0, info.getLastWidth(), info.getLastHeight());
                    } catch (Throwable e) { //also an Error, else no requested frame is drawn any more
                        final CommonStrings strings = CommonStrings.getInstance();
                        PreLogUtil.putOE(strings.EXCEPTION, this, strings.EXCEPTION, e);
                    }
                }
            }
        }).start();
    }

    //Before the size and displayable are read: a paint that finds a newer change requests another frame
    private boolean startRequestedFrame() {
        synchronized (this.frameLock) {
            if (this.frameRequested) {
                this.frameRequested = false;
                return true;
            }
            this.frameThreadRunning = false;
            return false;
        }
    }

    public void repaintRequest(int x, int y, int width, int height) {
        if (this.deviceCanvas.isDisposed()) return;
        final MIDletAccess midlet = MIDletBridge.getMIDletAccess();
        final DisplayAccess access = midlet == null ? null : midlet.getDisplayAccess();
        final Displayable current = access == null ? null : access.getCurrent();
        if (current == null) return;

        final SwtDeviceDisplay screen = (SwtDeviceDisplay) DeviceFactory.getDevice().getDeviceDisplay();
        final DisplayInfoSingleton info = DisplayInfoSingleton.getInstance();
        final int w = info.getLastWidth();
        final int h = info.getLastHeight();
        if (w <= 0 || h <= 0) return;

        final boolean reuseFrameImage;
        synchronized (this.frameLock) {
            reuseFrameImage = !this.frameInProgress;
            if (reuseFrameImage) this.frameInProgress = true;
        }
        if (reuseFrameImage) {
            try {
                this.repaintFrameImage(screen, current, x, y, w, h);
            } finally {
                synchronized (this.frameLock) {
                    this.frameInProgress = false;
                }
            }
            return;
        }

        final SwtMutableImage image = new SwtMutableImage(w, h);
        final SwtGraphics gc = ((SwtDisplayGraphics) image.getGraphics()).g;
        gc.useExclusiveContext();
        try {
            screen.paintDisplayable(gc, x, y, w, h, image);
            if (!screen.isFullScreenMode()) { screen.paintControls(gc); }
        } catch (Exception e) {
            final CommonStrings strings = CommonStrings.getInstance();
            PreLogUtil.putOE(strings.EXCEPTION, this, strings.EXCEPTION, e);
        } finally {
            gc.dispose();
        }

        this.display.syncExec(new ARunnable() {
            public void run() {
                if (deviceCanvas.isDisposed()) {
                    image.image.dispose();
                    return;
                }
                publishFrame(image, current, w, h);
                deviceCanvas.redraw();
            }
        });
    }

    private void repaintFrameImage(final SwtDeviceDisplay screen, final Displayable current, final int x, final int y, final int w, final int h) {
        final int index = this.frameIndex;
        SwtMutableImage image = this.frameImageArray[index];
        SwtDisplayGraphics displayGraphics = this.frameGraphicsArray[index];
        if (image == null || this.frameWidthArray[index] != w || this.frameHeightArray[index] != h) {
            if (image != null) {
                this.retiredImage = image;
                this.retiredGraphics = displayGraphics;
                this.frameImageArray[index] = null;
            }
            image = new SwtMutableImage(w, h);
            image.renewGc(w, h);
            displayGraphics = (SwtDisplayGraphics) image.getGraphics();
            displayGraphics.g.useExclusiveContext();
            displayGraphics.g.setImageSize(w, h);
            this.frameImageArray[index] = image;
            this.frameGraphicsArray[index] = displayGraphics;
            this.frameWidthArray[index] = w;
            this.frameHeightArray[index] = h;
        } else {
            //Same as a new image and its getGraphics(): the GC like a new one, the image filled white, and nothing
            //(translate, clip, color, font) left from the frame before
            image.renewGc(w, h);
            displayGraphics.g.resetState();
            displayGraphics.reset(displayGraphics.g, image);
            displayGraphics.setClip(0, 0, w, h);
        }

        final SwtGraphics gc = displayGraphics.g;
        try {
            screen.paintDisplayable(gc, x, y, w, h, image);
            if (!screen.isFullScreenMode()) { screen.paintControls(gc); }
        } catch (Exception e) {
            final CommonStrings strings = CommonStrings.getInstance();
            PreLogUtil.putOE(strings.EXCEPTION, this, strings.EXCEPTION, e);
        }

        final PublishFrameRunnable publishFrameRunnable = this.publishFrameRunnable;
        publishFrameRunnable.image = image;
        publishFrameRunnable.current = current;
        publishFrameRunnable.width = w;
        publishFrameRunnable.height = h;
        this.display.syncExec(publishFrameRunnable);
        //Only after the image is shown is the other image free to draw into
        this.frameIndex = 1 - index;
    }
}
