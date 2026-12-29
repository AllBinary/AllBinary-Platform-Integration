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

import java.net.URL;
import java.util.Enumeration;
import java.util.Hashtable;

import javax.microedition.lcdui.Font;
import org.allbinary.graphics.threed.SWTJOGLProcessor;
import org.microemu.app.Common;

import org.microemu.device.impl.FontManagerImpl;

public class SwtFontManager implements FontManagerImpl {

	static String FACE_SYSTEM_NAME = "SansSerif";

	static String FACE_MONOSPACE_NAME = "Monospaced";

	static String FACE_PROPORTIONAL_NAME = "SansSerif";

	static int SIZE_SMALL = 6;

	static int SIZE_MEDIUM = 8;

	static int SIZE_LARGE = 10;

	//AllBinary: the size of the default font, which the menus and all text without its own font use. SwtSystemFont makes
	//the font 6 smaller, so 18 is 12 point. This is the only place to change the text size of all games.
	private static final int DEFAULT_FONT_SIZE = 18;

	//AllBinary: the font that the system and proportional faces use. Call init afterwards for fonts that are already made.
	public static void setFaceName(final String name) {
		FACE_SYSTEM_NAME = name;
		FACE_PROPORTIONAL_NAME = name;
	}

	private Hashtable fonts = new Hashtable();

	//AllBinary: the fonts already looked up in fonts by their key (face, style and size bits, all below 128), so getFont
	//needs no Integer for each call. Used while holding the lock of fonts.
	private static final int FONT_ARRAY_SIZE = 128;
	private final org.microemu.device.impl.Font[] fontArray = new org.microemu.device.impl.Font[FONT_ARRAY_SIZE];

	private boolean antialiasing;

	public org.microemu.device.impl.Font getFont(Font meFont) {
    	//The text of JOGL has its own font and size
    	int meFontSize = meFont.getSize();
    	if (meFont == Font.getDefaultFont() && !SWTJOGLProcessor.getInstance().isJOGL()) {
    		meFontSize = DEFAULT_FONT_SIZE;
    	}
    	int key = 0;
    	key |= meFont.getFace();
    	key |= meFont.getStyle();
    	key |= meFontSize;
    	
    	org.microemu.device.impl.Font result = null;
    	if (key >= 0 && key < FONT_ARRAY_SIZE) {
    		synchronized (this.fonts) {
    			result = this.fontArray[key];
    		}
    		if (result != null) {
    			return result;
    		}
    	}

    	result = (org.microemu.device.impl.Font) this.fonts.get(new Integer(key));

	    if (result == null) {
	    	String name = null;
	    	if (meFont.getFace() == Font.FACE_SYSTEM) {
	    		name = FACE_SYSTEM_NAME;
	    	} else if (meFont.getFace() == Font.FACE_MONOSPACE) {
	    		name = FACE_MONOSPACE_NAME;
	    	} else if (meFont.getFace() == Font.FACE_PROPORTIONAL) {
	    		name = FACE_PROPORTIONAL_NAME;
	    	}
	    	String style = ",";
	    	if ((meFont.getStyle() & Font.STYLE_PLAIN) != 0) {
	    		style += "plain,";
	    	}
	    	if ((meFont.getStyle() & Font.STYLE_BOLD) != 0) {
	    		style += "bold,";
	    	}
	    	if ((meFont.getStyle() & Font.STYLE_ITALIC) != 0) {
	    		style += "italic,";
	    	}
	    	if ((meFont.getStyle() & Font.STYLE_ITALIC) != 0) {
	    		style += "underlined,";
	    	}
	    	style = style.substring(0, style.length() - 1);
	    	int size = 0;
	    	if (meFont.getSize() == Font.SIZE_SMALL) {
	    		size = SIZE_SMALL;
	    	} else if (meFont.getSize() == Font.SIZE_MEDIUM) {
	    		size = SIZE_MEDIUM;
	    	} else if (meFont.getSize() == Font.SIZE_LARGE) {
	    		size = SIZE_LARGE;
	    	}
                //Using the specified size breaks from the J2ME impl.
                if(Common.allowJ2SEFontSizing) {
                    //System.out.println(new StringBuffer().append("Sizeable J2SESystemFont: ").append(name).append(" style: ").append(style).append(" size: ").append(meFont.getSize()).toString());
                    result = new SwtSystemFont(name, style, meFontSize, this.antialiasing);
                } else {
                    //System.out.println(new StringBuffer().append("Sizeable J2SESystemFont: ").append(name).append(" style: ").append(style).append(" size: ").append(size).toString());
                    result = new SwtSystemFont(name, style, size, this.antialiasing);
                }
                
                //System.out.println("J2SEFontManager put - font");                
	    	this.fonts.put(new Integer(key), result);
	    }

	    if (key >= 0 && key < FONT_ARRAY_SIZE) {
	    	synchronized (this.fonts) {
	    		//Only the font that is still in fonts, init or setFont can have changed it
	    		if (this.fonts.get(new Integer(key)) == result) {
	    			this.fontArray[key] = result;
	    		}
	    	}
	    }

	    return result;
	}

	public void init() {
		synchronized (this.fonts) {
			this.fonts.clear();
			for (int index = 0; index < FONT_ARRAY_SIZE; index++) {
				this.fontArray[index] = null;
			}
		}
	}

	public int charWidth(Font f, char ch) {
		return this.getFont(f).charWidth(ch);
	}

	public int charsWidth(Font f, char[] ch, int offset, int length) {
		return this.getFont(f).charsWidth(ch, offset, length);
	}

	public int getBaselinePosition(Font f) {
		return this.getFont(f).getBaselinePosition();
	}

	public int getHeight(Font f) {
		return this.getFont(f).getHeight();
	}

	public int stringWidth(Font f, String str) {
		return this.getFont(f).stringWidth(str);
	}

	public boolean getAntialiasing() {
		return this.antialiasing;
	}

	public void setAntialiasing(boolean antialiasing) 
	{
		this.antialiasing = antialiasing;
		
		Enumeration en = this.fonts.elements();
		while (en.hasMoreElements()) {
			SwtFont font = (SwtFont) en.nextElement();
			font.setAntialiasing(antialiasing);
		}
	}

	public void setFont(String face, String style, String size, Object font) {
		int key = 0;
		
		if (face.equalsIgnoreCase("system")) {
			key |= Font.FACE_SYSTEM;
		} else if (face.equalsIgnoreCase("monospace")) {
			key |= Font.FACE_MONOSPACE;
		} else if (face.equalsIgnoreCase("proportional")) {
			key |= Font.FACE_PROPORTIONAL;
		}
		
		String testStyle = style.toLowerCase();
		if (testStyle.indexOf("plain") != -1) {
			key |= Font.STYLE_PLAIN;
		} 
		if (testStyle.indexOf("bold") != -1) {
			key |= Font.STYLE_BOLD;
		} 
		if (testStyle.indexOf("italic") != -1) {
			key |= Font.STYLE_ITALIC;
		} 
		if (testStyle.indexOf("underlined") != -1) {
			key |= Font.STYLE_UNDERLINED;
		}
		
		if (size.equalsIgnoreCase("small")) {
			key |= Font.SIZE_SMALL;
		} else if (size.equalsIgnoreCase("medium")) {
			key |= Font.SIZE_MEDIUM;
		} else if (size.equalsIgnoreCase("large")) {
			key |= Font.SIZE_LARGE;
		}
		
		synchronized (this.fonts) {
			this.fonts.put(new Integer(key), font);
			this.fontArray[key] = null;
		}
	}

	public org.microemu.device.impl.Font createSystemFont(String defName, String defStyle, int defSize, boolean antialiasing) {
		return new SwtSystemFont(defName, defStyle, defSize, antialiasing);
	}

	public org.microemu.device.impl.Font createTrueTypeFont(URL defUrl, String defStyle, int defSize, boolean antialiasing) {
		return new SwtTrueTypeFont(defUrl, defStyle, defSize, antialiasing);
	}

	@Override
	public int substringWidth(final Font f, final String str, final int offset, final int len) {
                return this.getFont(f).stringWidth(str.substring(offset, offset + len));
	}
	
}
