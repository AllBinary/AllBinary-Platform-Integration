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
import org.allbinary.thread.ARunnable;


import javax.microedition.lcdui.Displayable;

import org.eclipse.swt.graphics.RGBA;
import org.eclipse.swt.widgets.Canvas;

import org.microemu.DisplayAccess;
import org.microemu.DisplayComponent;
import org.microemu.MIDletAccess;
import org.microemu.MIDletBridge;
import org.microemu.app.ui.DisplayRepaintListener;
import org.microemu.device.Device;
import org.microemu.device.DeviceFactory;
import org.microemu.device.MutableImage;
import org.microemu.device.swt.SwtDeviceDisplay;
import org.microemu.device.swt.SwtDisplayGraphics;
import org.microemu.device.swt.SwtMutableImage;

import org.allbinary.graphics.displayable.DisplayInfoSingleton;
import org.allbinary.logic.communication.log.PreLogUtil;
import org.allbinary.string.CommonStrings;
import org.eclipse.swt.graphics.ImageData;

//TODO extends Canvas like in swing version
public class SwtDisplayComponent implements DisplayComponent
{
//    private static final String CREATE = "create: ";
//    private static final String DISPOSE_PREVIOUS = "dispose: ";
    
	private Canvas deviceCanvas;
	private SwtMutableImage displayImage = null;
	private Displayable renderedDisplayable;
	private DisplayRepaintListener displayRepaintListener;
	
	private Runnable redrawRunnable = new ARunnable()
	{
		public void run() 
		{
			if (!deviceCanvas.isDisposed()) {
				deviceCanvas.redraw();
			}
		}
	};


	SwtDisplayComponent(Canvas deviceCanvas)
	{
		this.deviceCanvas = deviceCanvas;
	}
	
	
	public void addDisplayRepaintListener(DisplayRepaintListener l)
	{
		this.displayRepaintListener = l;
	}


	public void removeDisplayRepaintListener(DisplayRepaintListener l)
	{
		if (this.displayRepaintListener == l) {
			this.displayRepaintListener = null;
		}
	}
	
	
	public SwtMutableImage getDisplayImage()
	{
		return this.displayImage;
	}


        private SwtMutableImage getScaledImage(SwtMutableImage displayImage) {

            final Device device = DeviceFactory.getDevice();
            final SwtDeviceDisplay deviceDisplay = (SwtDeviceDisplay) device.getDeviceDisplay();
            
            final ImageData imageData = displayImage.image.getImageData().scaledTo(deviceDisplay.getFullWidth(), deviceDisplay.getFullHeight());
            final SwtMutableImage scaledImage = new SwtMutableImage(SwtDeviceComponent.createImage(imageData));
            
            return scaledImage;
        }

	public void paint(SwtGraphics gc)
    {
        synchronized (this) {
            final Device device = DeviceFactory.getDevice();
            if (device == null) {
                return;
            }
            final SwtDeviceDisplay display = (SwtDeviceDisplay) device.getDeviceDisplay();
            final DisplayInfoSingleton info = DisplayInfoSingleton.getInstance();
            final int width = info.getLastWidth();
            final int height = info.getLastHeight();
            if (width <= 0 || height <= 0) {
                return;
            }
            // repaintRequest already rendered this frame, including the device controls.
            // On first exposure or resize a matching frame may not be available yet.
            if (this.displayImage != null && this.displayImage.getWidth() == width
                    && this.displayImage.getHeight() == height) {
                final MIDletAccess midlet = MIDletBridge.getMIDletAccess();
                final DisplayAccess access = midlet == null ? null : midlet.getDisplayAccess();
                if (access != null && access.getCurrent() == this.renderedDisplayable) {
                    gc.drawImage(this.displayImage.image, 0, 0);
                    return;
                }
            }
            display.paintDisplayable(gc, 0, 0, width, height);
            if (!display.isFullScreenMode()) {
                display.paintControls(gc);
            }
        }
    }

//        int lastWidth = -1;
//        int lastHeight = -1;
//        SwtMutableImage image = null;
  
	public void repaintRequest(int x, int y, int width, int height) 
	{
		if (!this.deviceCanvas.isDisposed()) {			
			final MIDletAccess ma = MIDletBridge.getMIDletAccess();
			if (ma == null) {
				return;
			}
			final DisplayAccess da = ma.getDisplayAccess();
			if (da == null) {
				return;
			}
			final Displayable current = da.getCurrent();
			if (current == null) {
				return;
			}

			final Device device = DeviceFactory.getDevice();
                        final SwtDeviceDisplay deviceDisplay = (SwtDeviceDisplay) device.getDeviceDisplay();
                        final DisplayInfoSingleton displayInfoSingleton = DisplayInfoSingleton.getInstance();
                        final int lastWidth = displayInfoSingleton.getLastWidth();
                        final int lastHeight = displayInfoSingleton.getLastHeight();
                        
                        //final SwtMutableImage image = new SwtMutableImage(width, height);
                        final SwtMutableImage image = new SwtMutableImage(lastWidth, lastHeight);
//                        if(this.lastWidth != width || this.lastHeight != height) {
//                            image = new SwtMutableImage(deviceWidth, deviceHeight);
//                            displayImage = image;
//                        }
			
                        //System.out.println(CREATE + this);
						
			final SwtGraphics gc = ((SwtDisplayGraphics) image.getGraphics()).g;
                        gc.useExclusiveContext();
			try {
                                //TWB - SwtDeviceDisplay - this is where the paint processing is called
				//deviceDisplay.paintDisplayable(gc, x, y, width, height);
                                deviceDisplay.paintDisplayable(gc, 0, 0, lastWidth, lastHeight);
				if (!deviceDisplay.isFullScreenMode()) {
					deviceDisplay.paintControls(gc);
				}
                                
                                //gc.setForeground(gc.getColor(new RGBA(255, 0, 0, 255)));
                                //final int border = 20;
                                //gc.drawRectangle(border, border, lastWidth - border, lastHeight - border);
                                //gc.drawRectangle(border, border, width - border, height - border);
                                
                        } catch(Exception e) {
                            final CommonStrings commonStrings = CommonStrings.getInstance();
                            PreLogUtil.putOE(commonStrings.EXCEPTION, this, commonStrings.EXCEPTION, e);
			} finally {
				gc.dispose();
			}

			synchronized (this) {
				if (this.displayImage != null) {
                                    //System.out.println(DISPOSE_PREVIOUS + this);
					this.displayImage.image.dispose();
				}
                                                                
				this.displayImage = image;
				this.renderedDisplayable = current;
			}
			
			//fireDisplayRepaint(displayImage);
	
                        this.deviceCanvas.getDisplay().syncExec(redrawRunnable);
			//deviceCanvas.getDisplay().asyncExec(redrawRunnable);
		}
	}
	
	
	private void fireDisplayRepaint(MutableImage image)
	{
		if (this.displayRepaintListener != null) {
			this.displayRepaintListener.repaintInvoked(image);
		}
	}
  
}
