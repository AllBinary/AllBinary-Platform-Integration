/*
 * AllBinary Open Source under General Public License (LGPL) version 2.1 or the Apache License (AL) Version 2.0
 * Copyright (c) 2011
 * Created By: Travis Berthelot
 */
package org.microemu.graphics.form.item;

import javax.microedition.lcdui.Font;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Screen;


import org.allbinary.AndroidUtil;
import org.allbinary.J2MEUtil;
import org.allbinary.game.configuration.feature.Features;
import org.allbinary.graphics.color.BasicColor;
import org.allbinary.graphics.font.MyFontProcessor;
import org.allbinary.graphics.form.item.ABCustomItemInterface;
import org.allbinary.graphics.opengles.OpenGLFeatureFactory;
import org.allbinary.graphics.threed.SWTJOGLProcessor;


public class TextItem extends CustomCustomItem
        implements ABCustomItemInterface
{
    //private Screen owner;

    protected int fontHeightP;
    private int offsetX;
    private int offsetY;
    //private int offsetWidth;
    private int width;

    public TextItem(String label, int layout, String altText,
                    BasicColor backgroundBasicColor, BasicColor foregroundBasicColor)
    {
        super(label, backgroundBasicColor, foregroundBasicColor);
    }

    @Override
    public void updateMeasurement(final Graphics graphics) {
        final Font font = graphics.getFont();
        this.fontHeightP = font.getHeight();

        final Features features = Features.getInstance();
        final boolean isOpenGL = features.isDefault(OpenGLFeatureFactory.getInstance().OPENGL);
        int offsetX;
        int offsetY;
        int offsetWidth;
        final String labelSet = this.getLabel();
        if(J2MEUtil.isHTML() || (SWTJOGLProcessor.getInstance().isJOGL() && isOpenGL)) {
            offsetX = 0;
            offsetY = 0;
            offsetWidth = font.stringWidth(labelSet) / 2;
        } else if(J2MEUtil.isJ2SE()) {
            offsetX = 0;
            offsetY = -4;
            //A font that the game loads needs less extra width than the font of the platform
            offsetWidth = font.stringWidth(labelSet) / (MyFontProcessor.getInstance().isFontLoaded() ? 4 : 3);
        } else if(AndroidUtil.isAndroid()) {
            offsetX = 0;
            offsetY = 0;
            offsetWidth = font.stringWidth(labelSet) / 4;
        } else {
            offsetX = 2;
            offsetY = 0;
            offsetWidth = 2;
        }
        this.offsetX = offsetX;
        this.offsetY = offsetY;
        //this.offsetWidth = offsetWidth;

        this.width = font.stringWidth(labelSet) + offsetWidth;

        this.myFontProcessor = MyFontProcessor.getInstance();
    }

    @Override
    public void setOwner(Screen owner)
    {
        //this.owner = owner;
    }

    @Override
    public int getMinimumWidth()
    {
        return this.width;
    }

    @Override
    public int getMinimumHeight()
    {
        return this.fontHeightP;
    }

    @Override
    protected int getMinContentHeight()
    {
        return this.fontHeightP;
    }

    @Override
    protected int getMinContentWidth()
    {
        return this.width;
    }

    @Override
    protected int getPrefContentHeight(int width)
    {
        return this.fontHeightP;
    }

    @Override
    protected int getPrefContentWidth(int height)
    {
        return this.width;
    }

    @Override
    public void paintXY(Graphics graphics, int x, int y)
    {
        this.myFontProcessor.process(graphics);

        graphics.setColor(this.getLabelStringComponent().getForegroundBasicColor().intValue());
        graphics.drawString(this.getLabel(), x + this.offsetX, y + this.offsetY, 0);
    }

    @Override
    public void paintUnselected(Graphics graphics, int x, int y)
    {
        this.myFontProcessor.process(graphics);

        graphics.drawString(this.getLabel(), x + this.offsetX, y + this.offsetY, 0);
    }
}
