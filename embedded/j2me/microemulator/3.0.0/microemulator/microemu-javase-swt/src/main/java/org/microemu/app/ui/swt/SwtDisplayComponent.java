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

    public void paint(SwtGraphics gc) {
        final Device device = DeviceFactory.getDevice();
        if (device == null) return;
        final SwtDeviceDisplay screen = (SwtDeviceDisplay) device.getDeviceDisplay();
        final DisplayInfoSingleton info = DisplayInfoSingleton.getInstance();
        final int width = info.getLastWidth();
        final int height = info.getLastHeight();
        if (width <= 0 || height <= 0) return;

        final SwtMutableImage frame = this.displayImage;
        if (frame != null && frame.getWidth() == width && frame.getHeight() == height) {
            final MIDletAccess midlet = MIDletBridge.getMIDletAccess();
            final DisplayAccess access = midlet == null ? null : midlet.getDisplayAccess();
            if (access != null && access.getCurrent() == this.renderedDisplayable) {
                final int fullWidth = screen.getFullWidth();
                final int fullHeight = screen.getFullHeight();
                if (width == fullWidth && height == fullHeight) {
                    gc.drawImage(frame.image, 0, 0);
                } else if (fullWidth > 0 && fullHeight > 0) {
                    gc.drawImage(frame.image, 0, 0, width, height, 0, 0, fullWidth, fullHeight);
                }
                return;
            }
        }
        // First exposure, resize or a display change can precede the next frame.
        screen.paintDisplayable(gc, 0, 0, width, height);
        if (!screen.isFullScreenMode()) screen.paintControls(gc);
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
        final SwtMutableImage image = new SwtMutableImage(w, h);
        final SwtGraphics gc = ((SwtDisplayGraphics) image.getGraphics()).g;
        gc.useExclusiveContext();
        try {
            screen.paintDisplayable(gc, x, y, w, h);
            if (!screen.isFullScreenMode()) screen.paintControls(gc);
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
                replaceFrame(image, current);
                deviceCanvas.redraw();
            }
        });
    }
}
