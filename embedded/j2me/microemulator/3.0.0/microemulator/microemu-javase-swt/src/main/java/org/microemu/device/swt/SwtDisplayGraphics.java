/*
 * MicroEmulator 
 * Copyright (C) 2001 Bartek Teodorczyk <barteo@barteo.net>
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
 * 
 * Contributor(s): 
 *   3GLab
 */

package org.microemu.device.swt;

import javax.microedition.lcdui.Image;
import javax.microedition.lcdui.game.Sprite;

import org.eclipse.swt.graphics.Color;
import org.eclipse.swt.graphics.ImageData;
import org.eclipse.swt.graphics.PaletteData;
import org.eclipse.swt.widgets.Display;
//import org.eclipse.swt.graphics.RGB;
import org.eclipse.swt.graphics.RGBA;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.graphics.Transform;
import org.microemu.DisplayAccess;
import org.microemu.MIDletBridge;
import org.microemu.app.BareMain;
import org.microemu.app.ui.swt.ImageFilter;
import org.microemu.app.ui.swt.SwtGraphics;
import org.microemu.device.Device;
import org.microemu.device.DeviceFactory;
//import org.microemu.device.DisplayGraphics;
import org.microemu.device.MutableImage;
import org.allbinary.thread.SynchObject;


public class SwtDisplayGraphics extends javax.microedition.lcdui.Graphics //implements DisplayGraphics 
{
	private static final SynchObject CLASS_LOCK_OBJECT = new SynchObject();

	public SwtGraphics g;

	protected MutableImage image;
	private int color = 0;
	private javax.microedition.lcdui.Font currentFont = javax.microedition.lcdui.Font.getDefaultFont();
	private ImageFilter filter;

	
	public SwtDisplayGraphics(SwtGraphics a_g, MutableImage a_image) 
	{
		this.image = a_image;
	
                this.initG(a_g);

                Device device = DeviceFactory.getDevice();
		if (device.getDeviceDisplay().isColor()) {
			this.filter = RGBImageFilter.getInstance();
		} else {
			if (device.getDeviceDisplay().numColors() == 2) {
				this.filter = BWImageFilter.getInstance();
			} else {
				this.filter = GrayImageFilter.getInstance();
			}
		}                            
	}

        //AllBinary: puts this object in the state of new SwtDisplayGraphics(a_g, a_image) so SwtDeviceDisplay can reuse it
        public void reset(final SwtGraphics a_g, final MutableImage a_image) {
            this.image = a_image;
            this.color = 0;
            this.currentFont = javax.microedition.lcdui.Font.getDefaultFont();
            super.translate(-this.getTranslateX(), -this.getTranslateY());

            this.initG(a_g);

            Device device = DeviceFactory.getDevice();
            if (device.getDeviceDisplay().isColor()) {
                this.filter = RGBImageFilter.getInstance();
            } else {
                if (device.getDeviceDisplay().numColors() == 2) {
                    this.filter = BWImageFilter.getInstance();
                } else {
                    this.filter = GrayImageFilter.getInstance();
                }
            }
        }

        public void initG(final SwtGraphics g) {
		
            this.g = g;

            Device device = DeviceFactory.getDevice();
            
                final org.microemu.device.impl.Color backgroundColor = ((SwtDeviceDisplay) device.getDeviceDisplay()).getBackgroundColor();
		final int backgroundArgb = 0xff000000 | (backgroundColor.getRed() << 16) | (backgroundColor.getGreen() << 8) | backgroundColor.getBlue();
                g.setBackground(g.getColor(filteredColor(null, backgroundArgb)));
                
		SwtFont tmpFont = (SwtFont) ((SwtFontManager) device.getFontManager()).getFont(this.currentFont);
		g.setFont(tmpFont.getFont());		
        }
	
	public MutableImage getImage() 
	{
		return this.image;
	}

	
	public int getColor() 
	{
		return this.color;
	}

	
	public void setColor(int RGB) 
	{
		this.color = RGB;

        this.g.setForeground(this.g.getColor(filteredColor(this.filter, RGB)));
    }

    // Only device-independent color values are shared across graphics contexts.
    private static final int COLOR_BUCKETS = 256;
    private static final int COLORS_PER_BUCKET = 4;
    private static final int[] colorKeys = new int[COLOR_BUCKETS * COLORS_PER_BUCKET];
    private static final ImageFilter[] colorFilters = new ImageFilter[COLOR_BUCKETS * COLORS_PER_BUCKET];
    private static final RGBA[] colorValues = new RGBA[COLOR_BUCKETS * COLORS_PER_BUCKET];
    private static final int[] nextColor = new int[COLOR_BUCKETS];

    private static RGBA filteredColor(ImageFilter filter, int argb) {
        synchronized (SwtDisplayGraphics.CLASS_LOCK_OBJECT) {
        final int bucket = (argb ^ (argb >>> 7) ^ (argb >>> 15) ^ (argb >>> 23)) & (COLOR_BUCKETS - 1);
        final int first = bucket * COLORS_PER_BUCKET;
        for (int i = first; i < first + COLORS_PER_BUCKET; i++) {
            if (colorKeys[i] == argb && colorFilters[i] == filter && colorValues[i] != null) {
                return colorValues[i];
            }
        }
        final RGBA input = new RGBA((argb >>> 16) & 255, (argb >>> 8) & 255, argb & 255, argb >>> 24);
        final RGBA result = filter == null ? input : filter.filterRGB(0, 0, input);
        final int slot = first + nextColor[bucket];
        nextColor[bucket] = (nextColor[bucket] + 1) % COLORS_PER_BUCKET;
        colorKeys[slot] = argb;
        colorFilters[slot] = filter;
        colorValues[slot] = result;
        return result;
        }
    }

	
	public javax.microedition.lcdui.Font getFont() 
	{
		return this.currentFont;
	}

	
	public void setFont(javax.microedition.lcdui.Font font) 
	{
		this.currentFont = font;
		SwtFont tmpFont = (SwtFont)((SwtFontManager) DeviceFactory.getDevice().getFontManager()).getFont(this.currentFont);
		this.g.setFont(tmpFont.getFont());
	}

	
	public void clipRect(int x, int y, int width, int height) 
	{
		Rectangle rect = new Rectangle(x, y, width, height);

		if (rect.x < getClipX()) {
			rect.x = this.getClipX();
		}

		if (rect.y < getClipY()) {
			rect.y = this.getClipY();
		}

		if (x + width > getClipX() + getClipWidth()) {
			rect.width = this.getClipX() + this.getClipWidth() - rect.x;
		} else {
			rect.width = x + width - rect.x;
		}

		if (y + height > getClipY() + getClipHeight()) {
			rect.height = this.getClipY() + this.getClipHeight() - rect.y;
		} else {
			rect.height = y + height - rect.y;
		}

		this.setClip(rect.x, rect.y, rect.width, rect.height);
	}

	
	public void setClip(int x, int y, int width, int height) 
	{
		this.g.setClipping(x, y, width, height);
	}

	
	public int getClipX() 
	{
		Rectangle rect = this.g.getClipping();
		if (rect == null) {
			return 0;
		} else {
			return rect.x;
		}
	}

	
	public int getClipY() 
	{
		Rectangle rect = this.g.getClipping();
		if (rect == null) {
			return 0;
		} else {
			return rect.y;
		}
	}

	
	public int getClipHeight() 
	{
		Rectangle rect = this.g.getClipping();
		if (rect == null) {
			DisplayAccess da = MIDletBridge.getMIDletAccess().getDisplayAccess();
			return da.getCurrent().getHeight();
		} else {
			return rect.height;
		}
	}

	
	public int getClipWidth() 
	{
		Rectangle rect = this.g.getClipping();
		if (rect == null) {
			DisplayAccess da = MIDletBridge.getMIDletAccess().getDisplayAccess();
			return da.getCurrent().getWidth();
		} else {
			return rect.width;
		}
	}

	
	public void drawArc(int x, int y, int width, int height, int startAngle, int arcAngle) 
	{
		this.g.drawArc(x, y, width, height, startAngle, arcAngle);
	}

	
	public void drawImage(Image img, int x, int y, int anchor) 
	{
            img.getPlatformImage().drawImage(img, x, y, anchor, this, this.g);
	}

	
	public void drawLine(int x1, int y1, int x2, int y2) 
	{
		this.g.drawLine(x1, y1, x2, y2);
	}

	
	public void drawRect(int x, int y, int width, int height) 
	{
            //g.drawRectangle(x, y, width, height);
		this.drawLine(x, y, x + width, y);
		this.drawLine(x + width, y, x + width, y + height);
		this.drawLine(x + width, y + height, x, y + height);
		this.drawLine(x, y + height, x, y);
	}


	public void drawRegion(Image src, int x_src, int y_src, int width, int height, int transform, int x_dst, int y_dst, int anchor) {
            src.getPlatformImage().drawRegion(src, x_src, y_src, width, height, transform, x_dst, y_dst, anchor, this);
	}


    public void drawRGB(final int[] rgbData, final int offset, final int scanlength,
            final int x, final int y, final int width, final int height, final boolean processAlpha) {
        if (rgbData == null) { throw new NullPointerException(); }
        if (width <= 0 || height <= 0) { return; }
        final long last = offset + (long)(height - 1) * scanlength;
        if (Math.min(offset,last) < 0 || Math.max(offset,last) + width > rgbData.length) {
            throw new ArrayIndexOutOfBoundsException();
        }
        final ImageData data = new ImageData(width,height,32,new PaletteData(0xff0000,0xff00,0xff));
        if (processAlpha) { data.alphaData = new byte[width*height]; }
        for (int row = 0; row < height; row++) {
            final int start = offset + row * scanlength;
            data.setPixels(0,row,width,rgbData,start);
            if (processAlpha) {
                for (int col = 0; col < width; col++) {
                    data.alphaData[row*width+col] = (byte)(rgbData[start+col] >>> 24);
                }
            }
        }
        // org.eclipse.swt.graphics.Image shares its name with javax.microedition.lcdui.Image.
        final org.eclipse.swt.graphics.Image image = new org.eclipse.swt.graphics.Image(Display.getDefault(),data);
        try {
            this.g.drawImage(image,x,y);
        } finally {
            image.dispose();
        }
    }
	
	
    public void fillTriangle(int x1, int y1, int x2, int y2, int x3, int y3) {
		int[] points = new int[6];
		points[0] = x1;
		points[1] = y1;
		points[2] = x2;
		points[3] = y2;
		points[4] = x3;
		points[5] = y3;

		this.g.fillPolygon(points);
	}


	public void drawRoundRect(int x, int y, int width, int height, int arcWidth, int arcHeight) 
	{
		this.g.drawRoundRectangle(x, y, width, height, arcWidth, arcHeight);
	}

	
	public void drawString(String str, int x, int y, int anchor) 
	{
		int newx = x;
		int newy = y;

		if (anchor == 0) {
			anchor = javax.microedition.lcdui.Graphics.TOP | javax.microedition.lcdui.Graphics.LEFT;
		}

		if ((anchor & javax.microedition.lcdui.Graphics.VCENTER) != 0) {
			newy -= this.g.getFontMetrics().getAscent();
		} else if ((anchor & javax.microedition.lcdui.Graphics.BOTTOM) != 0) {
			newy -= g.getFontMetrics().getHeight();
		}
		if ((anchor & javax.microedition.lcdui.Graphics.HCENTER) != 0) {
			newx -= this.g.stringWidth(str) / 2;
		} else if ((anchor & javax.microedition.lcdui.Graphics.RIGHT) != 0) {
			newx -= g.stringWidth(str);
		}

		boolean textAntialiasing = ((SwtFontManager) DeviceFactory.getDevice().getFontManager()).getAntialiasing();
		boolean graphicsAntialiasing = this.g.getAntialias();
		if (textAntialiasing != graphicsAntialiasing) {
			this.g.setAntialias(textAntialiasing);
		}
		
		this.g.drawString(str, newx, newy, true);
		
		if (textAntialiasing != graphicsAntialiasing) {
			this.g.setAntialias(graphicsAntialiasing);
		}

		if ((this.currentFont.getStyle() & javax.microedition.lcdui.Font.STYLE_UNDERLINED) != 0) {
			this.g.drawLine(newx, newy + 1, newx + this.g.stringWidth(str), newy + 1);
		}
	}

        public void drawSubstring(String str, int offset, int len, int x, int y, int anchor) {
            this.drawString(str.substring(offset, offset + len), x, y, anchor);
        }
	
	public void fillArc(int x, int y, int width, int height, int startAngle, int arcAngle) 
	{
        Color background = this.g.backgroundForFill();
        this.g.setBackground(this.g.foregroundForFill());
        try {
            this.g.fillArc(x, y, width, height, startAngle, arcAngle);
        } finally {
            this.g.setBackground(background);
        }
	}

	
	public void fillRect(int x, int y, int width, int height) 
	{
        Color background = this.g.backgroundForFill();
        this.g.setBackground(this.g.foregroundForFill());
        try {
            this.g.fillRectangle(x, y, width, height);
        } finally {
            this.g.setBackground(background);
        }
	}

	
	public void fillRoundRect(int x, int y, int width, int height, int arcWidth, int arcHeight) 
	{
		final Color background = this.g.backgroundForFill();
        this.g.setBackground(this.g.foregroundForFill());
        try {
            this.g.fillRoundRectangle(x, y, width, height, arcWidth, arcHeight);
        } finally {
            this.g.setBackground(background);
        }
	}

	
	public void translate(int x, int y) 
	{
		super.translate(x, y);
		this.g.translate(x, y);
	}

}
