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

import javax.microedition.lcdui.PostLoadImageProcessor;
import org.allbinary.graphics.displayable.CanvasStrings;

import org.eclipse.swt.graphics.ImageData;
import org.eclipse.swt.graphics.PaletteData;
import org.eclipse.swt.graphics.RGB;

import org.microemu.app.ui.swt.SwtDeviceComponent;

public class SwtImmutableImage extends javax.microedition.lcdui.Image {
    /**
     * Wraps an existing SWT image without decoding its pixel data again.
     */
    public static SwtImmutableImage newFromNative(final String name, final org.eclipse.swt.graphics.Image image) {
        return new SwtImmutableImage(name, image);
    }


    private final String FONT_ATLAS = CanvasStrings.getInstance().FONT_ATLAS;

    public org.eclipse.swt.graphics.Image image = null;

    private int width;
    private int height;
    
    public SwtImmutableImage(final String name, final int width, final int height) {
        super(name, null);
        
        this.width = width;
        this.height = height;
    }

    public SwtImmutableImage(final String name, final PostLoadImageProcessor postLoadImageProcessor) {
        super(name, postLoadImageProcessor);
    }
    
    //private Transform transform = new Transform(null);
    public SwtImmutableImage(final String name, final org.eclipse.swt.graphics.Image image) {
        super(name, null);
        this.init(image);
    }

    public SwtImmutableImage(final SwtMutableImage image) {
        super(image.getName(), null);
        this.init(SwtDeviceComponent.createImage((org.eclipse.swt.graphics.Image) image.getImage()));
    }

    @Override
    public void init(final Object image2) {
        if(image2 == null) throw new RuntimeException();
        final org.eclipse.swt.graphics.Image image = (org.eclipse.swt.graphics.Image) image2;
        this.image = image;
        this.platformImage = new PostLoadPlatformImmutableImage(); //PostLoadPlatformImmutableImage.getInstance();
    }
    
    
//    public Transform getTransform() {
//        return transform;
//    }
//
//    public void setTransform(Transform transform) {
//        this.transform = transform;
//    }

    //org.eclipse.swt.graphics.Image
    public Object getImage() {
        return this.image;
    }

    public int getWidth() {
//        final int aWidth = this.platformImage.getWidth(this.image, this.width);
//        System.out.println(this.getName() + "2width: " + aWidth);
//        return aWidth;
          return this.platformImage.getSurfaceWidth(this.image, this.width);
    }

    public int getHeight() {
//        final int aHeight = this.platformImage.getHeight(this.image, this.height);
//        System.out.println(this.getName() + "2height: " + aHeight);
//        return aHeight;
          return this.platformImage.getSurfaceHeight(this.image, this.height);
    }
    
    private int depth;
    public int getDepth() {
        return this.depth;
    }
    
    public void getRGB(final int[] argb, final int offset, final int scanlength, final int x, final int y, final int width, final int height) {
        this.platformImage.getRGB(argb, offset, scanlength, x, y, width, height, this);
    }
    
    //A pixel of a direct palette as 0xRRGGBB, like PaletteData.getRGB without making an RGB
    private int toRGB(final PaletteData palette, final int pixel) {
        int red = pixel & palette.redMask;
        red = (palette.redShift < 0) ? red >>> -palette.redShift : red << palette.redShift;
        int green = pixel & palette.greenMask;
        green = (palette.greenShift < 0) ? green >>> -palette.greenShift : green << palette.greenShift;
        int blue = pixel & palette.blueMask;
        blue = (palette.blueShift < 0) ? blue >>> -palette.blueShift : blue << palette.blueShift;
        return ((red & 0xFF) << 16) | ((green & 0xFF) << 8) | (blue & 0xFF);
    }

    public void getRGB2(final int[] argb, final int offset, final int scanlength, final int x, final int y, final int width, final int height) {
        if (width <= 0 || height <= 0) {
            return;
        }
        if (x < 0 || y < 0 || x + width > getWidth() || y + height > getHeight()) {
            throw new IllegalArgumentException("Specified area exceeds bounds of image");
        }
        if ((scanlength < 0 ? -scanlength : scanlength) < width) {
            throw new IllegalArgumentException("abs value of scanlength is less than width");
        }
        if (argb == null) {
            throw new NullPointerException("null rgbData");
        }
        if (offset < 0 || offset + width > argb.length) {
            throw new ArrayIndexOutOfBoundsException();
        }
        if (scanlength < 0) {
            if (offset + scanlength * (height - 1) < 0) {
                throw new ArrayIndexOutOfBoundsException();
            }
        } else {
            if (offset + scanlength * (height - 1) + width > argb.length) {
                throw new ArrayIndexOutOfBoundsException();
            }
        }

//        System.out.println("TWB immutable id: " + img);
//        //final byte[] alphas = new byte[width];
        final ImageData imageData = this.image.getImageData();
        this.depth = imageData.depth;
        //System.out.println("TWB mutable id: " + img);
        final PaletteData palette = imageData.palette;
        final byte[] alphas = new byte[width];
        for (int row=0; row<height; row++) {
            final int start = offset+row*scanlength;
            imageData.getPixels(x,y+row,width,argb,start);
            if (imageData.alphaData != null) {
                imageData.getAlphas(x,y+row,width,alphas,0);
            }
            for (int col=0; col<width; col++) {
                final int pixel = argb[start+col];
                final int rgb;
                if (palette.isDirect) {
                    rgb = this.toRGB(palette,pixel);
                } else {
                    final RGB color = palette.getRGB(pixel);
                    rgb = (color.red<<16) | (color.green<<8) | color.blue;
                }
                final int alpha = pixel == imageData.transparentPixel && imageData.transparentPixel != -1 ? 0 :
                        imageData.alphaData != null ? alphas[col]&255 : imageData.alpha>=0 ? imageData.alpha : 255;
                argb[start+col] = alpha == 0 && this.getName() == this.FONT_ATLAS ? 0 : (alpha<<24) | rgb;
            }
        }

//        if (width > 130 && height > 130) {
//            final StringMaker stringMaker = new StringMaker();
//            for (int i = 0; i < size; i++) {
//                stringMaker.append(Integer.toHexString(argb[i])).append(CommonSeps.getInstance().SPACE);
//            }
//            System.out.println(stringMaker.toString());
//        }
        
    }

    public void setRGB2(final int[] argb, final int offset, final int scanlength, final int x, final int y, final int width, final int height) {
        if (this.width <= 0 || this.height <= 0) {
            return;
        }
        if (x < 0 || y < 0 || x + this.width > getWidth() || y + this.height > getHeight()) {
            throw new IllegalArgumentException("Specified area exceeds bounds of image");
        }
        if ((scanlength < 0 ? -scanlength : scanlength) < this.width) {
            throw new IllegalArgumentException("abs value of scanlength is less than width");
        }
        if (argb == null) {
            throw new NullPointerException("null rgbData");
        }
        if (offset < 0 || offset + this.width > argb.length) {
            throw new ArrayIndexOutOfBoundsException();
        }
        if (scanlength < 0) {
            if (offset + scanlength * (this.height - 1) < 0) {
                throw new ArrayIndexOutOfBoundsException();
            }
        } else {
            if (offset + scanlength * (this.height - 1) + this.width > argb.length) {
                throw new ArrayIndexOutOfBoundsException();
            }
        }

        final ImageData imageData = this.image.getImageData();
        this.depth = imageData.depth;
        for (int i = 0; i < this.height; i++) {
            imageData.setPixels(x, y + i, width, argb, offset + i * scanlength);
        }
    }

    public static final int TYPE = 1;

    public int getType() {
        return TYPE;
    }
    
}
