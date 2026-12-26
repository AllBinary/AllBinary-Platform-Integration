/*
 *  MicroEmulator
 *  Copyright (C) 2001 Bartek Teodorczyk <barteo@barteo.net>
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
 
package org.microemu.device.swt;

import org.microemu.device.impl.Color;
//import org.eclipse.swt.graphics.RGB;
import org.eclipse.swt.graphics.RGBA;
import org.microemu.app.ui.swt.ImageFilter;
import org.microemu.device.DeviceFactory;



public final class RGBImageFilter implements ImageFilter
{

    private static final RGBImageFilter instance = new RGBImageFilter();

    /**
     * @return the instance
     */
    public static RGBImageFilter getInstance() {
        return RGBImageFilter.instance;
    }
    
    private final Color backgroundColor;
    private final Color foregroundColor;
    // Desktop color tools can require unmodified source channels before sprite tinting.
    private final boolean fullColor = Boolean.getBoolean("allbinary.swt.fullColor");

    private RGBImageFilter() {
        // Class initialization can run on the repaint worker while SWT waits for this filter.
        // The device palette already exposes the channels without any SWT resource allocation.
        final SwtDeviceDisplay display = (SwtDeviceDisplay) DeviceFactory.getDevice().getDeviceDisplay();
        this.backgroundColor = display.getBackgroundColor();
        this.foregroundColor = display.getForegroundColor();
    }

    private static int channel(final int value, final int background, final int foreground) {
        return Math.min(background,foreground) + value * Math.abs(foreground-background) / 255;
    }

    @Override
    public RGBA filterRGB(final int x, final int y, final RGBA rgb) {
        if (this.fullColor) {
            return new RGBA(rgb.rgb.red,rgb.rgb.green,rgb.rgb.blue,rgb.alpha);
        }
        final int red = RGBImageFilter.channel(rgb.rgb.red,this.backgroundColor.getRed(),this.foregroundColor.getRed());
        final int green = RGBImageFilter.channel(rgb.rgb.green,this.backgroundColor.getGreen(),this.foregroundColor.getGreen());
        final int blue = RGBImageFilter.channel(rgb.rgb.blue,this.backgroundColor.getBlue(),this.foregroundColor.getBlue());
        return new RGBA(red,green,blue,rgb.alpha);
    }
}
