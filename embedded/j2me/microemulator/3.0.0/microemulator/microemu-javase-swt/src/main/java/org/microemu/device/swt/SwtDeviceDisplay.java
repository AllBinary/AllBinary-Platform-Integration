/*
 *  MicroEmulator
 *  Copyright (C) 2002 Bartek Teodorczyk <barteo@barteo.net>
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

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.Enumeration;
import java.util.Hashtable;
import java.util.Vector;

import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import javax.microedition.lcdui.game.GameCanvas;
import javax.microedition.lcdui.game.Sprite;

import org.allbinary.string.CommonStrings;
import org.allbinary.game.configuration.feature.Features;
import org.allbinary.graphics.displayable.BaseScalable;
import org.allbinary.graphics.displayable.DisplayInfoSingleton;
import org.allbinary.graphics.opengles.OpenGLFeatureFactory;
import org.allbinary.graphics.threed.SWTJOGLProcessor;

import org.allbinary.logic.communication.log.LogUtil;
import org.allbinary.logic.string.StringMaker;
import org.allbinary.thread.SynchObject;

import org.eclipse.swt.graphics.Font;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.graphics.ImageData;
import org.eclipse.swt.graphics.PaletteData;
import org.eclipse.swt.graphics.RGBA;
//import org.eclipse.swt.graphics.RGB;
import org.microemu.DisplayAccess;
import org.microemu.device.EmulatorContext;
import org.microemu.MIDletAccess;
import org.microemu.MIDletBridge;
import org.microemu.app.ui.swt.ImageFilter;
import org.microemu.app.ui.swt.SwtDeviceComponent;
import org.microemu.app.ui.swt.SwtDisplayComponent;
import org.microemu.app.ui.swt.SwtGraphics;
import org.microemu.app.util.IOUtils;
import org.microemu.device.Device;
import org.microemu.device.DeviceFactory;
import org.microemu.device.InputMethod;
import org.microemu.device.ResourceCallbackStrings;
import org.microemu.device.impl.Button;
import org.microemu.device.impl.Color;
import org.microemu.device.impl.DeviceDisplayImpl;
import org.microemu.device.impl.PositionedImage;
import org.microemu.device.impl.Rectangle;
import org.microemu.device.impl.Shape;
import org.microemu.device.impl.SoftButton;

public class SwtDeviceDisplay extends DeviceDisplayImpl {
    private final SynchObject lockObject = new SynchObject();

    protected final LogUtil logUtil = LogUtil.getInstance();
    private final Hashtable<String, SwtImmutableImage> systemImages =
        new Hashtable<String, SwtImmutableImage>();

    
    private final CommonStrings commonStrings = CommonStrings.getInstance();
    
    private static SwtDeviceDisplay DEFAULT_INSTANCE = 
        new SwtDeviceDisplay(SwtEmulatorContext.getInstance());
    private static SwtDeviceDisplay instance = SwtDeviceDisplay.DEFAULT_INSTANCE;
        

    /**
     * @return the instance
     */
    public static SwtDeviceDisplay getInstance() {
        return SwtDeviceDisplay.instance;
    }

    public static SwtDeviceDisplay getInstance(EmulatorContext swtEmulatorContext) {
        instance = new SwtDeviceDisplay(swtEmulatorContext);
        return SwtDeviceDisplay.instance;
    }

    private final ResourceCallbackStrings resourceCallbackStrings = ResourceCallbackStrings.getInstance();

    private final RepaintProcessor repaintProcessor = SWTJOGLProcessor.getInstance().isJOGL() ? RepaintProcessor.getInstance() : SwtRepaintProcessor.getInstance();
    
    private final DisplayInfoSingleton displayInfoSingleton = DisplayInfoSingleton.getInstance();
    
	EmulatorContext context;

	Rectangle displayRectangle;

	Rectangle displayPaintable;

	boolean isColor;

	int numColors;

	int numAlphaLevels;

	Color backgroundColor;

	Color foregroundColor;
        RGBA foregroundColorRBGA;

	PositionedImage mode123Image;

	PositionedImage modeAbcUpperImage;

	PositionedImage modeAbcLowerImage;

        SwtGraphicsProcessor foregroundGraphicsProcessor = SwtGraphicsProcessor.getInstance();
        
        public float ratio = 1.0f;
        
	public SwtDeviceDisplay(EmulatorContext context) {
		this.context = context;                
            final Features features = Features.getInstance();

            final OpenGLFeatureFactory openGLFeatureFactory = OpenGLFeatureFactory.getInstance();

            if (features.isFeature(openGLFeatureFactory.OPENGL_2D)
                || features.isFeature(openGLFeatureFactory.OPENGL_3D)
                || features.isFeature(openGLFeatureFactory.OPENGL_2D_AND_3D)) {
                this.displayInfoSingleton.setScalableListener(new SwtOpenGLScalable());
            } else {
                this.displayInfoSingleton.setScalableListener(new SwtScalable());
            }
                
	}

    class SwtScalable extends BaseScalable
    {
        private float lastRatio = Float.MIN_VALUE;
        private final String SCALE_VIEW_METHOD_NAME = "scaleView";
        private final String RATIO_LABEL = "ratio: ";

        public float getRatio(final float ratio) {
            return ratio;
        }
        
        public int getLeft(final int xOffset)
        {
            //return (int) (xOffset) >> 1;
            return 0;
        }

        public int getTop(final int yOffset)
        {
            //return (yOffset) >> 1;
            return 0;
        }

        public void scale(final float ratio)
        {       
            if(this.lastRatio != ratio)
            {
                logUtil.putF(new StringMaker().append(RATIO_LABEL).appendfloat(ratio).toString(), this, SCALE_VIEW_METHOD_NAME);
                //set the scale value here
                SwtDeviceDisplay.this.ratio = ratio;
                this.lastRatio = ratio;
            } else {
                //logUtil.putF(new StringMaker().append("Unchanged").append(RATIO_LABEL).append(ratio).toString(), this, SCALE_VIEW_METHOD_NAME);
            }
        }

    }

    class SwtOpenGLScalable extends SwtScalable
    {
        public float getRatio(final float ratio) {
            return ratio;
        }
        
        public int getLeft(final int xOffset)
        {
            return 0;
        }

        public int getTop(final int yOffset)
        {
            return 0;
        }

        public void scale(final float ratio)
        {
            super.scale(ratio);
        }
        
    }

	public boolean flashBacklight(int duration) {
		// TODO
		return false;
	}
        
	public SwtMutableImage getDisplayImage() {
            return ((SwtDisplayComponent) this.context.getDisplayComponent()).getDisplayImage();
	}

	public int getHeight() {
            //System.out.println(this + " - getHeight: " + displayPaintable);
		return this.displayPaintable.height;
	}

	public int getWidth() {
		return this.displayPaintable.width;
	}

	public int getFullHeight() {
		return this.displayRectangle.height;
	}

	public int getFullWidth() {
		return this.displayRectangle.width;
	}

	public boolean isColor() {
		return this.isColor;
	}

	public boolean isFullScreenMode() {
		MIDletAccess ma = MIDletBridge.getMIDletAccess();
		if (ma == null) {
			return false;
		} else {
			DisplayAccess da = ma.getDisplayAccess();
			if (da == null) {
				return false;
			} else {
				return da.isFullScreenMode();
			}
		}
	}

	public int numAlphaLevels() {
		return this.numAlphaLevels;
	}

	public int numColors() {
		return this.numColors;
	}

	//AllBinary: the RGBA of rgbaBackgroundColor, made again when backgroundColor is another color
	private Color rgbaBackgroundColor;
	private RGBA backgroundColorRGBA;

	private RGBA getBackgroundColorRGBA() {
		synchronized (this.lockObject) {
		if (this.backgroundColorRGBA == null || this.rgbaBackgroundColor != this.backgroundColor) {
			this.backgroundColorRGBA = new RGBA(this.backgroundColor.getRed(), this.backgroundColor.getGreen(), this.backgroundColor.getBlue(), 255);
			this.rgbaBackgroundColor = this.backgroundColor;
		}
		return this.backgroundColorRGBA;
		}
	}

	public void paintControls(SwtGraphics g) {
		Device device = DeviceFactory.getDevice();

		g.setBackground(g.getColor(this.getBackgroundColorRGBA()));
		g.fillRectangle(0, 0, displayRectangle.width, displayPaintable.y);
//		g.fillRectangle(0, displayPaintable.y, displayPaintable.x, displayPaintable.height);
//		g.fillRectangle(displayPaintable.x + displayPaintable.width, displayPaintable.y, displayRectangle.width
//				- displayPaintable.x - displayPaintable.width, displayPaintable.height);
//		g.fillRectangle(0, displayPaintable.y + displayPaintable.height, displayRectangle.width,
//				displayRectangle.height - displayPaintable.y - displayPaintable.height);

//		g.setForeground(this.foregroundGraphicsProcessor.getColor(g, this.foregroundColorRBGA));
                g.setForeground(g.getColor(this.foregroundColorRBGA));

		for (Enumeration s = device.getSoftButtons().elements(); s.hasMoreElements();) {
			((SwtSoftButton) s.nextElement()).paint(g);
		}

		int inputMode = device.getInputMethod().getInputMode();
                //SwtImmutableImage
		if (inputMode == InputMethod.INPUT_123) {
			g.drawImage((org.eclipse.swt.graphics.Image) mode123Image.getImage().getImage(), mode123Image.getRectangle().x,
					this.mode123Image.getRectangle().y);
		} else if (inputMode == InputMethod.INPUT_ABC_UPPER) {
			g.drawImage((org.eclipse.swt.graphics.Image) modeAbcUpperImage.getImage().getImage(),
					this.modeAbcUpperImage.getRectangle().x, this.modeAbcUpperImage.getRectangle().y);
		} else if (inputMode == InputMethod.INPUT_ABC_LOWER) {
			g.drawImage((org.eclipse.swt.graphics.Image) modeAbcLowerImage.getImage().getImage(),
					this.modeAbcLowerImage.getRectangle().x, this.modeAbcLowerImage.getRectangle().y);
		}
	}

//        private MutableImage lastImage;
        //private SwtDisplayGraphics swtDisplayGraphics;
            
        //TWB - this is where the paint processing is called
	public void paintDisplayable(final SwtGraphics g, final int x, final int y, final int width, final int height) {
                this.paintDisplayable(g,x,y,width,height,this.getDisplayImage());
        }

        public void paintDisplayable(final SwtGraphics g, final int x, final int y, final int width, final int height,
                final SwtMutableImage displayImage) {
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

//                g.setForeground(this.foregroundGraphicsProcessor.getColor(g, this.foregroundColorRBGA));
                g.setForeground(g.getColor(this.foregroundColorRBGA));

                //AllBinary: when the clipping was set through g it is saved as ints instead of a getClipping() Rectangle
                final boolean oldClipSet = g.isClippingSet();
                final int oldClipX = g.getClippingX();
                final int oldClipY = g.getClippingY();
                final int oldClipWidth = g.getClippingWidth();
                final int oldClipHeight = g.getClippingHeight();
		final org.eclipse.swt.graphics.Rectangle oldclip = oldClipSet ? this.noRectangle : g.getClipping();
                final boolean shouldTranslate = !(current.getTypeAsInt() == Canvas.TYPE) || ((Canvas) current).getWidth() != this.displayRectangle.width || ((Canvas) current).getHeight() != this.displayRectangle.height;
		if (shouldTranslate) {
			g.translate(displayPaintable.x, displayPaintable.y);
		}

                g.setClipping(x, y, width, height);
//                g.setClipping(new org.eclipse.swt.graphics.Rectangle(x, y, width, height));

		final Font oldf = g.getFont();
                // The off-screen renderer supplies its active frame before publication.
                //AllBinary: one SwtDisplayGraphics is reused (reset like a new one) unless another thread is painting with it
                final boolean reuseDisplayGraphics;
                synchronized (this.displayGraphicsLock) {
                    reuseDisplayGraphics = !this.displayGraphicsInUse;
                    if (reuseDisplayGraphics) this.displayGraphicsInUse = true;
                }
                final SwtDisplayGraphics swtDisplayGraphics;
                if (reuseDisplayGraphics) {
                    if (this.displayGraphics == null) {
                        this.displayGraphics = new SwtDisplayGraphics(g, displayImage);
                    } else {
                        this.displayGraphics.reset(g, displayImage);
                    }
                    swtDisplayGraphics = this.displayGraphics;
                } else {
                    swtDisplayGraphics = new SwtDisplayGraphics(g, displayImage);
                }
                try {
//                if(swtDisplayGraphics == null) {
//                    swtDisplayGraphics = new SwtDisplayGraphics(g, displayImage);
//                } else //if(lastImage != getDisplayImage()) 
//                {
//                    swtDisplayGraphics.image = displayImage;
//                    swtDisplayGraphics.initG(g);
//                }
                
                da.paint(swtDisplayGraphics);
//                da.paint(new SwtDisplayGraphics(g, getDisplayImage()));
                } finally {
                    if (reuseDisplayGraphics) {
                        synchronized (this.displayGraphicsLock) {
                            this.displayGraphicsInUse = false;
                        }
                    }
                }

		g.setFont(oldf);
		if (shouldTranslate) {
			g.translate(-displayPaintable.x, -displayPaintable.y);
		}
                if (oldClipSet) {
                    g.setClipping(oldClipX, oldClipY, oldClipWidth, oldClipHeight);
                } else {
                    g.setClipping(oldclip);
                }

        }

        private final org.eclipse.swt.graphics.Rectangle noRectangle = new org.eclipse.swt.graphics.Rectangle(0, 0, 0, 0);
        private final Object displayGraphicsLock = new Object();
        private boolean displayGraphicsInUse;
        private SwtDisplayGraphics displayGraphics;

	public void repaint(int x, int y, int width, int height) {
            this.repaintProcessor.repaint(context, x, y, width, height);
	}

	public void setScrollDown(boolean state) {
		Enumeration en = DeviceFactory.getDevice().getSoftButtons().elements();
		while (en.hasMoreElements()) {
			SoftButton button = (SoftButton) en.nextElement();
			if (button.getType() == SoftButton.TYPE_ICON && button.getName().equals(this.commonStrings.DOWN)) {
				button.setVisible(state);
			}
		}
	}

	public void setScrollUp(boolean state) {
		Enumeration en = DeviceFactory.getDevice().getSoftButtons().elements();
		while (en.hasMoreElements()) {
			SoftButton button = (SoftButton) en.nextElement();
			if (button.getType() == SoftButton.TYPE_ICON && button.getName().equals(this.commonStrings.UP)) {
				button.setVisible(state);
			}
		}
	}

	public Rectangle getDisplayRectangle() {
		return this.displayRectangle;
	}

	public Rectangle getDisplayPaintable() {
		return this.displayPaintable;
	}

	public Color getBackgroundColor() {
		return this.backgroundColor;
	}

	public Color getForegroundColor() {
		return this.foregroundColor;
	}

	public Image createImage(int width, int height) {
		if (width <= 0 || height <= 0) {
			throw new IllegalArgumentException();
		}

		return new SwtMutableImage(width, height);
	}

	public Image createImage(String name) throws IOException {
		return this.getImage(name);
	}

	public Image createImage(javax.microedition.lcdui.Image source) {
		if (source.isMutable()) {
			//return new SwtImmutableImage((SwtMutableImage) source);
                        return (SwtMutableImage) source;
		} else {
			return source;
		}
	}

	public Image createImage(byte[] imageData, int imageOffset, int imageLength) {
		ByteArrayInputStream is = new ByteArrayInputStream(imageData, imageOffset, imageLength);
		try {
			return this.getImage(is);
		} catch (IOException ex) {
			throw new IllegalArgumentException(ex.toString());
		}
	}

	public Image createImage(InputStream is) throws IOException {
		if (is == null) {
			throw new IOException();
		}

		return this.getImage(is);
	}

        public Image createImageLater(final String name, final int width, final int height)
        {
            return new SwtImmutableImage(name, width, height);
            //return new SwtMutableImage(name, width, height);
        }        
        
	public void setNumAlphaLevels(int i) {
		numAlphaLevels = i;
	}

	/*
	 * (non-Javadoc)
	 * 
	 * @see com.barteo.emulator.device.impl.DeviceDisplayImpl#setNumColors(int)
	 */
	public void setNumColors(int i) {
		numColors = i;
	}

	/*
	 * (non-Javadoc)
	 * 
	 * @see com.barteo.emulator.device.impl.DeviceDisplayImpl#setIsColor(boolean)
	 */
	public void setIsColor(boolean b) {
		isColor = b;
	}

	/*
	 * (non-Javadoc)
	 * 
	 * @see com.barteo.emulator.device.impl.DeviceDisplayImpl#setBackgroundColor(java.awt.Color)
	 */
	public void setBackgroundColor(Color color) {
		backgroundColor = color;
	}

	/*
	 * (non-Javadoc)
	 * 
	 * @see com.barteo.emulator.device.impl.DeviceDisplayImpl#setForegroundColor(java.awt.Color)
	 */
	public void setForegroundColor(Color color) {
		this.foregroundColor = color;
                this.foregroundColorRBGA = new RGBA(this.foregroundColor.getRed(), this.foregroundColor.getGreen(), this.foregroundColor.getBlue(), 255);
                this.foregroundGraphicsProcessor = new NewColorSwtGraphicsProcessor(this);
	}

	/*
	 * (non-Javadoc)
	 * 
	 * @see com.barteo.emulator.device.impl.DeviceDisplayImpl#setDisplayRectangle(java.awt.Rectangle)
	 */
	public void setDisplayRectangle(Rectangle rectangle) {
		displayRectangle = rectangle;
                //System.out.println(this + " - setDisplayRectangle: " + rectangle);
	}

	/*
	 * (non-Javadoc)
	 * 
	 * @see com.barteo.emulator.device.impl.DeviceDisplayImpl#setDisplayPaintable(java.awt.Rectangle)
	 */
	public void setDisplayPaintable(Rectangle rectangle) {
            //this.displayInfoSingleton.setLastSize(rectangle.width, rectangle.height, "setDisplayPaintable");
		displayPaintable = rectangle;
	}

	/*
	 * (non-Javadoc)
	 * 
	 * @see com.barteo.emulator.device.impl.DeviceDisplayImpl#setMode123Image(com.barteo.emulator.device.impl.PositionedImage)
	 */
	public void setMode123Image(PositionedImage object) {
		mode123Image = object;
	}

	/*
	 * (non-Javadoc)
	 * 
	 * @see com.barteo.emulator.device.impl.DeviceDisplayImpl#setModeAbcLowerImage(com.barteo.emulator.device.impl.PositionedImage)
	 */
	public void setModeAbcLowerImage(PositionedImage object) {
		modeAbcLowerImage = object;
	}

	/*
	 * (non-Javadoc)
	 * 
	 * @see com.barteo.emulator.device.impl.DeviceDisplayImpl#setModeAbcUpperImage(com.barteo.emulator.device.impl.PositionedImage)
	 */
	public void setModeAbcUpperImage(PositionedImage object) {
		modeAbcUpperImage = object;
	}

        private final String URL = "URL";
	public Image createSystemImage(URL url) throws IOException {
		if (url.toString().startsWith("file:")) {
            final String path = url.getPath();
            if (new File(path).isFile()) {
                SwtImmutableImage cached = systemImages.get(path);
                if (cached == null) {
                    final org.eclipse.swt.graphics.Image nativeImage =
                        new org.eclipse.swt.graphics.Image(Display.getCurrent(), path);
                    cached = new SwtImmutableImage(this.URL, (javax.microedition.lcdui.PostLoadImageProcessor) null);
                    cached.init(nativeImage);
                    systemImages.put(path, cached);
                }
                return cached;
            }
        }
        return new SwtImmutableImage( this.URL, SwtDeviceComponent.createImage(url.openStream()));
                //return new SwtMutableImage( URL, SwtDeviceComponent.createImage(url.openStream()));
	}

	private Image getImage(String str) throws IOException {
		// TODO not always true, there could be some loading images before
		// invoke startApp, right now getCurrentMIDlet returns prevoius MIDlet
		Object midlet = MIDletBridge.getCurrentMIDlet();
		if (midlet == null) {
			midlet = getClass();
		}
		InputStream is = midlet.getClass().getResourceAsStream(str);

		if (is == null) {
			throw new IOException(str + " could not be found.");
		}
		try {
			return this.getImage(is);
		} finally {
			IOUtils.closeQuietly(is);
		}
	}

	private Image getImage(InputStream is) throws IOException {
		ImageFilter filter = null;
		if (isColor()) {
			filter = RGBImageFilter.getInstance();
		} else {
			if (numColors() == 2) {
				filter = BWImageFilter.getInstance();
			} else {
				filter = GrayImageFilter.getInstance();
			}
		}

		return new SwtImmutableImage(this.resourceCallbackStrings.INPUT_STREAM, SwtDeviceComponent.createImage(is, filter));
                //return new SwtMutableImage(this.resourceCallbackStrings.INPUT_STREAM, SwtDeviceComponent.createImage(is, filter));
	}

	public Button createButton(int skinVersion, String name, Shape shape, int keyCode, String keyboardKeys,
			String keyboardChars, Hashtable inputToChars, boolean modeChange) {
		return new SwtButton(name, shape, keyCode, keyboardKeys, inputToChars);
	}

	public SoftButton createSoftButton(int skinVersion, String name, Shape shape, int keyCode, String keyName,
			Rectangle paintable, String alignmentName, Vector commands, javax.microedition.lcdui.Font font) {
		return new SwtSoftButton(name, shape, keyCode, keyName, paintable, alignmentName, commands, font);
	}

	public SoftButton createSoftButton(int skinVersion, String name, Rectangle paintable, Image normalImage,
			Image pressedImage) {
		return new SwtSoftButton(name, paintable, normalImage, pressedImage);
	}

        private final String RGB = "from_rgb";
	//An ARGB int as a pixel of a direct palette, the reverse of PaletteData.getRGB
	private int toPixel(final PaletteData palette, final int argb) {
		final int red = (argb >>> 16) & 0xFF;
		final int green = (argb >>> 8) & 0xFF;
		final int blue = argb & 0xFF;
		final int redPart = (palette.redShift < 0) ? red << -palette.redShift : red >>> palette.redShift;
		final int greenPart = (palette.greenShift < 0) ? green << -palette.greenShift : green >>> palette.greenShift;
		final int bluePart = (palette.blueShift < 0) ? blue << -palette.blueShift : blue >>> palette.blueShift;
		return (redPart & palette.redMask) | (greenPart & palette.greenMask) | (bluePart & palette.blueMask);
	}

	public Image createRGBImage(int[] rgb, int width, int height, boolean processAlpha) {
		if (rgb == null)
			throw new NullPointerException();
		if (width <= 0 || height <= 0)
			throw new IllegalArgumentException();

		org.eclipse.swt.graphics.Image img = SwtDeviceComponent.createImage(width, height);
		ImageData imageData = img.getImageData();

		if (!processAlpha) {
			// we should eliminate the transparency info
			// but can't touch the original array
			// so we just create another
			int l = rgb.length;

			int[] rgbAux = new int[l];
			for (int i = 0; i < l; i++)
				rgbAux[i] = rgb[i] | 0xff000000;
			rgb = rgbAux;
		}

		//The blank SWT image is a 32 bit DIB on Windows (masks 0xFF00/0xFF0000/0xFF000000), so the ARGB ints are moved
		//to the pixel order of its palette, and the alpha goes to the alpha data instead of a color byte.
		final PaletteData palette = imageData.palette;
		final boolean isARGBOrder = palette.redMask == 0xFF0000 && palette.greenMask == 0xFF00 && palette.blueMask == 0xFF;
		final int[] pixels;
		if (palette.isDirect && !isARGBOrder) {
			final int size = width * height;
			pixels = new int[size];
			for (int i = 0; i < size; i++) {
				pixels[i] = this.toPixel(palette, rgb[i]);
			}
		} else {
			pixels = rgb;
		}

		final byte[] alphas = new byte[width];
		for (int y = 0; y < height; y++) {
			imageData.setPixels(0, y, width, pixels, y * width);
			if (processAlpha) {
				for (int x = 0; x < width; x++) {
					alphas[x] = (byte) (rgb[y * width + x] >>> 24);
				}
				imageData.setAlphas(0, y, width, alphas, 0);
			}
		}

//		ImageFilter filter = null;
//		if (isColor()) {
//			filter = new RGBImageFilter();
//		} else {
//			if (numColors() == 2) {
//				filter = new BWImageFilter();
//			} else {
//				filter = new GrayImageFilter();
//			}
//		}

		return new SwtImmutableImage(this.RGB, SwtDeviceComponent.createImage(imageData));
                //return new SwtMutableImage(RGB, SwtDeviceComponent.createImage(imageData));
	}

	public Image createImage(Image image, int x, int y, int width, int height, int transform) {
		if (image == null) {
			throw new NullPointerException();
		}
		if (x + width > image.getWidth() || y + height > image.getHeight() || width <= 0 || height <= 0 || x < 0
				|| y < 0) {
			throw new IllegalArgumentException("Area out of Image");
		}

		int[] rgbData = new int[height * width];
		int[] rgbTransformedData = new int[height * width];
		if (image.getType() == SwtImmutableImage.TYPE) {
			((SwtImmutableImage) image).getRGB(rgbData, 0, width, x, y, width, height);
		} else {
			((SwtMutableImage) image).getRGB(rgbData, 0, width, x, y, width, height);
		}

		int colIncr, rowIncr, offset;

		switch (transform) {
		case Sprite.TRANS_NONE: {
			offset = 0;
			colIncr = 1;
			rowIncr = 0;
			break;
		}
		case Sprite.TRANS_ROT90: {
			offset = (height - 1) * width;
			colIncr = -width;
			rowIncr = (height * width) + 1;
			int temp = width;
			width = height;
			height = temp;
			break;
		}
		case Sprite.TRANS_ROT180: {
			offset = (height * width) - 1;
			colIncr = -1;
			rowIncr = 0;
			break;
		}
		case Sprite.TRANS_ROT270: {
			offset = width - 1;
			colIncr = width;
			rowIncr = -(height * width) - 1;
			int temp = width;
			width = height;
			height = temp;
			break;
		}
		case Sprite.TRANS_MIRROR: {
			offset = width - 1;
			colIncr = -1;
			rowIncr = width << 1;
			break;
		}
		case Sprite.TRANS_MIRROR_ROT90: {
			offset = (height * width) - 1;
			colIncr = -width;
			rowIncr = (height * width) - 1;
			int temp = width;
			width = height;
			height = temp;
			break;
		}
		case Sprite.TRANS_MIRROR_ROT180: {
			offset = (height - 1) * width;
			colIncr = 1;
			rowIncr = -(width << 1);
			break;
		}
		case Sprite.TRANS_MIRROR_ROT270: {
			offset = 0;
			colIncr = width;
			rowIncr = -(height * width) + 1;
			int temp = width;
			width = height;
			height = temp;
			break;
		}
		default:
			throw new IllegalArgumentException("Bad transform");
		}

		// now the loops!
		for (int row = 0, i = 0; row < height; row++, offset += rowIncr) {
			for (int col = 0; col < width; col++, offset += colIncr, i++) {
				rgbTransformedData[i] = rgbData[offset];
			}
		}
		// to aid gc
		rgbData = null;
		image = null;

		return createRGBImage(rgbTransformedData, width, height, true);
	}

	public boolean isResizable() {
		// TODO Auto-generated method stub
		return false;
	}

	public void setResizable(boolean state) {
		// TODO Auto-generated method stub

	}

	@Override
	public Image createImage(int width, int height, boolean withAlpha, int fillColor) {
            return new SwtMutableImage(width, height);
	}

	@Override
	public void flushGraphics(GameCanvas gameCanvas, int x, int y, int width,
			int height) {
		// TODO Auto-generated method stub
		
	}

	@Override
	public Graphics getGraphics(GameCanvas gameCanvas) {
		// TODO Auto-generated method stub
		return null;
	}

}