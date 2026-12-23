/*
 *  MicroEmulator
 *  Copyright (C) 2002-2003 Bartek Teodorczyk <barteo@barteo.net>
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


import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Color;
import org.eclipse.swt.graphics.Device;
import org.eclipse.swt.graphics.Font;
import org.eclipse.swt.graphics.FontMetrics;
import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Image;
//import org.eclipse.swt.graphics.RGB;
import org.eclipse.swt.graphics.RGBA;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.graphics.Transform;
import org.eclipse.swt.widgets.Display;


public class SwtGraphics 
{
	private Device display;
	private GC gc;
	private int transX = 0;
	private int transY = 0;
    private boolean ownsContext;
    private Color background;
    private Color foreground;

    public static SwtGraphics forImage(Image image) {
        SwtGraphics graphics = new SwtGraphics(new GC(image));
        graphics.ownsContext = true;
        return graphics;
    }

    /** Called when the owner has exclusive use of the native GC until disposal. */
    public void useExclusiveContext() {
        this.ownsContext = true;
    }

    public Color backgroundForFill() {
        if (!this.ownsContext) {
            return this.gc.getBackground();
        }
        if (this.background == null || this.background.isDisposed()) {
            this.background = this.gc.getBackground();
        }
        return this.background;
    }

    public Color foregroundForFill() {
        if (!this.ownsContext) {
            return this.gc.getForeground();
        }
        if (this.foreground == null || this.foreground.isDisposed()) {
            this.foreground = this.gc.getForeground();
        }
        return this.foreground;
    }
	

	public SwtGraphics(Display display) 
	{
		this.display = display;
		this.gc = new GC(display);
        this.ownsContext = true;
	}


	public SwtGraphics(GC gc)
	{
		this.gc = gc;
                this.display = gc.getDevice();
	}


	public void dispose()
	{
		this.gc.dispose();
		this.disposeColors();
	}

	//AllBinary: the Colors made by getColor, kept until dispose. The table has room for two times colorCount or more
	//and is searched with the ARGB value, so a color that is already there needs no key object.
	private static final int COLOR_LIMIT = 256;
	private int[] colorKeyArray;
	private Color[] colorArray;
	private int colorCount;

	private void disposeColors()
	{
		if (this.colorArray != null) {
			final int size = this.colorArray.length;
			for (int index = 0; index < size; index++) {
				if (this.colorArray[index] != null) {
					this.colorArray[index].dispose();
				}
			}
			this.colorArray = null;
			this.colorKeyArray = null;
			this.colorCount = 0;
		}
	}

	//The index of the color or of the free place for it
	private int getColorIndex(final int key)
	{
		final int mask = this.colorArray.length - 1;
		int index = (key ^ (key >>> 7) ^ (key >>> 15) ^ (key >>> 23)) & mask;
		while (this.colorArray[index] != null && this.colorKeyArray[index] != key) {
			index = (index + 1) & mask;
		}
		return index;
	}

	private void growColors()
	{
		final int[] oldColorKeyArray = this.colorKeyArray;
		final Color[] oldColorArray = this.colorArray;
		final int size = oldColorArray.length;
		this.colorKeyArray = new int[size * 2];
		this.colorArray = new Color[size * 2];
		for (int index = 0; index < size; index++) {
			if (oldColorArray[index] != null) {
				final int newIndex = this.getColorIndex(oldColorKeyArray[index]);
				this.colorKeyArray[newIndex] = oldColorKeyArray[index];
				this.colorArray[newIndex] = oldColorArray[index];
			}
		}
	}

	//AllBinary: for the graphics of a frame image, which SwtDisplayComponent keeps. Puts this object in the state of a new
	//one after the image's GC was reset. Only the Colors stay, unless there are too many of them.
	void resetState()
	{
		this.transX = 0;
		this.transY = 0;
		this.background = null;
		this.foreground = null;
		this.clippingSet = false;
		this.transformSet = false;
		if (this.colorCount > COLOR_LIMIT) {
			this.disposeColors();
		}
	}


        public void setTransform(final Transform transform) {
            this.gc.setTransform(transform);
            this.transformSet = true;
            this.gc.setAntialias(SWT.ON);
            this.gc.setInterpolation(SWT.HIGH);
        }

	public void drawImage(Image image, int srcX, int srcY, int srcWidth, int srcHeight,
			int destX, int destY, int destWidth, int destHeight) 
	{            
		this.gc.drawImage(image, srcX, srcY, srcWidth, srcHeight, destX + this.transX, destY + this.transY, destWidth, destHeight);
	}


	public void drawImage(Image image, int x, int y) 
	{
		this.gc.drawImage(image, x + this.transX, y + this.transY);
	}
	
	
	public void translate(int x, int y)
	{
		this.transX += x;
		this.transY += y;
	}
	
	
//	public Color getColor(RGB rgb)
//	{
//		if (colors == null) {
//			colors = new HashMap();
//		}
//		
//		Color result = (Color) colors.get(rgb);
//		if (result == null) {
//			result = new Color(display, rgb);
//			colors.put(rgb, result);
//		}
//		
//		return result;
//	}

        //TWB - Required SWT 4.5
	public Color getColor(final RGBA rgb)
	{
		final int key = (rgb.alpha << 24) | (rgb.rgb.red << 16) | (rgb.rgb.green << 8) | rgb.rgb.blue;

		if (this.colorArray == null) {
			this.colorKeyArray = new int[16];
			this.colorArray = new Color[16];
		}
		
		int index = this.getColorIndex(key);
		Color result = this.colorArray[index];
		if (result == null) {
			result = new Color(this.display, rgb);
			this.colorCount++;
			if (this.colorCount * 2 > this.colorArray.length) {
				this.growColors();
				index = this.getColorIndex(key);
			}
			this.colorKeyArray[index] = key;
			this.colorArray[index] = result;
		}
		
		return result;
	}
        

	public FontMetrics getFontMetrics() 
	{
		return this.gc.getFontMetrics();
	}


	public void setFont(Font font) 
	{
		this.gc.setFont(font);
	}


	public Color getBackground() 
	{
		return this.gc.getBackground();
	}


	public Color getForeground() 
	{
		return this.gc.getForeground();
	}


	public void setBackground(Color color) 
	{
		this.gc.setBackground(color);
        if (this.ownsContext) {
            this.background = color;
        }
	}


	public void setForeground(Color color) 
	{
		this.gc.setForeground(color);
        if (this.ownsContext) {
            this.foreground = color;
        }
                this.gc.setAlpha(color.getAlpha());
	}


	//AllBinary: the size of the image drawn on, set when it is known
	private int imageWidth;
	private int imageHeight;
	private boolean transformSet;
	private Rectangle visibleClipping;

	void setImageSize(int width, int height)
	{
		this.imageWidth = width;
		this.imageHeight = height;
	}

	//AllBinary: when the clipping and the image size are known the part of the clipping inside the image, which is what
	//the GC returns, is kept in one Rectangle until it changes. Callers only read it.
	public Rectangle getClipping() 
	{
		if (this.imageWidth > 0 && this.clippingSet && !this.transformSet && this.clippingWidth > 0 && this.clippingHeight > 0) {
			final int left = Math.max(this.clippingX, 0);
			final int top = Math.max(this.clippingY, 0);
			final int width = Math.min(this.clippingX + this.clippingWidth, this.imageWidth) - left;
			final int height = Math.min(this.clippingY + this.clippingHeight, this.imageHeight) - top;
			if (width > 0 && height > 0) {
				final Rectangle rect = this.visibleClipping;
				if (rect == null || rect.x != left || rect.y != top || rect.width != width || rect.height != height) {
					this.visibleClipping = new Rectangle(left, top, width, height);
				}
				return this.visibleClipping;
			}
		}
		return this.gc.getClipping();
	}


	public void setClipping(int x, int y, int width, int height)
	{
		this.gc.setClipping(x + this.transX, y + this.transY, width, height);
		this.setClippingSet(x + this.transX, y + this.transY, width, height);
	}

	//AllBinary: the clipping set through this object is also kept as ints (GC coordinates, like getClipping()) so a
	//caller can save and restore it without a getClipping() Rectangle. Unknown until a clipping is set here.
	private boolean clippingSet;
	private int clippingX;
	private int clippingY;
	private int clippingWidth;
	private int clippingHeight;

	private void setClippingSet(int x, int y, int width, int height)
	{
		this.clippingSet = true;
		this.clippingX = x;
		this.clippingY = y;
		this.clippingWidth = width;
		this.clippingHeight = height;
	}

	public boolean isClippingSet()
	{
		return this.clippingSet;
	}

	public int getClippingX()
	{
		return this.clippingX;
	}

	public int getClippingY()
	{
		return this.clippingY;
	}

	public int getClippingWidth()
	{
		return this.clippingWidth;
	}

	public int getClippingHeight()
	{
		return this.clippingHeight;
	}


	public void drawArc(int x, int y, int width, int height, int startAngle, int endAngle) 
	{
		this.gc.drawArc(x + this.transX, y + this.transY, width, height, startAngle, endAngle);
	}


	public void drawLine(int x1, int y1, int x2, int y2) 
	{
		this.gc.drawLine(x1 + this.transX, y1 + this.transY, x2 + this.transX, y2 + this.transY);
	}

        public void drawRectangle(int x, int y, int width, int height) 
	{
		this.gc.drawRectangle(x + this.transX, y + this.transY, width - x, height - y);
	}

	public void drawRoundRectangle(int x, int y, int width, int height, int arcWidth, int arcHeight) 
	{
		this.gc.drawRoundRectangle(x + this.transX, y + this.transY, width - x, height - y, arcWidth, arcHeight);
	}


	public void drawString(String string, int x, int y, boolean isTransparent) 
	{
		this.gc.drawString(string, x + this.transX, y + this.transY, isTransparent);
	}


	public void fillArc(int x, int y, int width, int height, int startAngle, int endAngle) 
	{
		this.gc.fillArc(x + this.transX, y + this.transY, width, height, startAngle, endAngle);
	}


	public void fillPolygon(int[] pointArray) 
	{
		this.gc.fillPolygon(pointArray);
	}


	public void fillRectangle(int x, int y, int width, int height) 
	{
		this.gc.fillRectangle(x + this.transX, y + this.transY, width, height);
	}


	public void fillRoundRectangle(int x, int y, int width, int height, int arcWidth, int arcHeight) 
	{
		this.gc.fillRoundRectangle(x + this.transX, y + this.transY, width, height, arcWidth, arcHeight);
	}


	public int stringWidth(String string) 
	{
		return this.gc.stringExtent(string).x;
	}


	public Font getFont() 
	{
		return this.gc.getFont();
	}


	public void setClipping(Rectangle rect) 
	{
		//AllBinary: same clipping as setClipping(new Rectangle(...)) without making a Rectangle
		this.gc.setClipping(rect.x + this.transX, rect.y + this.transY, rect.width, rect.height);
		this.setClippingSet(rect.x + this.transX, rect.y + this.transY, rect.width, rect.height);
	}
	
	
	public boolean getAntialias()
	{
		if (this.gc.getAntialias() == SWT.ON) {
			return  true;
		} else {
			return false;
		}
	}
	
	
	public void setAntialias(boolean antialias)
	{
		if (antialias) {
			this.gc.setAntialias(SWT.ON);
		} else {
			this.gc.setAntialias(SWT.OFF);
		}
	}

}
