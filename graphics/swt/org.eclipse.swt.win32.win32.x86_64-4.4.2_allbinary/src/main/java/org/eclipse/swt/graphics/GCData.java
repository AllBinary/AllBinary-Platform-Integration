/*******************************************************************************
 * Copyright (c) 2000, 2009 IBM Corporation and others.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License v1.0
 * which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v10.html
 *
 * Contributors:
 *     IBM Corporation - initial API and implementation
 *******************************************************************************/
package org.eclipse.swt.graphics;

 
import org.eclipse.swt.*;
import org.eclipse.swt.internal.win32.*;

/**
 * Instances of this class are descriptions of GCs in terms
 * of unallocated platform-specific data fields.
 * <p>
 * <b>IMPORTANT:</b> This class is <em>not</em> part of the public
 * API for SWT. It is marked public only so that it can be shared
 * within the packages provided by SWT. It is not available on all
 * platforms, and should never be called from application code.
 * </p>
 * @see <a href="http://www.eclipse.org/swt/">Sample code and further information</a>
 * @noreference This class is not intended to be referenced by clients
 */
public final class GCData {
	public Device device;
	public int style, state = -1;
	public int foreground = -1;
	public int background = -1;
	public Font font;
	public Pattern foregroundPattern;
	public Pattern backgroundPattern;
	public int lineStyle = SWT.LINE_SOLID;
	public float lineWidth;
	public int lineCap = SWT.CAP_FLAT;
	public int lineJoin = SWT.JOIN_MITER;
	public float lineDashesOffset;
	public float[] lineDashes;
	public float lineMiterLimit = 10;
	public int alpha = 0xFF;

	public Image image;
	public PAINTSTRUCT ps;
	public int layout = -1;
	public long /*int*/ hPen, hOldPen, hBrush, hOldBrush, hNullBitmap,
		hwnd, gdipGraphics, gdipPen, gdipBrush, gdipFgBrush, gdipBgBrush,
		gdipFont, hGDIFont;
	public float gdipXOffset, gdipYOffset;
	public int uiState = 0;
	public boolean focusDrawn;

	//AllBinary: puts every field back to its initial value so a control can reuse one GCData for each paint
	public void reset() {
		this.device = null;
		this.style = 0;
		this.state = -1;
		this.foreground = -1;
		this.background = -1;
		this.font = null;
		this.foregroundPattern = null;
		this.backgroundPattern = null;
		this.lineStyle = SWT.LINE_SOLID;
		this.lineWidth = 0;
		this.lineCap = SWT.CAP_FLAT;
		this.lineJoin = SWT.JOIN_MITER;
		this.lineDashesOffset = 0;
		this.lineDashes = null;
		this.lineMiterLimit = 10;
		this.alpha = 0xFF;
		this.image = null;
		this.ps = null;
		this.layout = -1;
		this.hPen = 0;
		this.hOldPen = 0;
		this.hBrush = 0;
		this.hOldBrush = 0;
		this.hNullBitmap = 0;
		this.hwnd = 0;
		this.gdipGraphics = 0;
		this.gdipPen = 0;
		this.gdipBrush = 0;
		this.gdipFgBrush = 0;
		this.gdipBgBrush = 0;
		this.gdipFont = 0;
		this.hGDIFont = 0;
		this.gdipXOffset = 0;
		this.gdipYOffset = 0;
		this.uiState = 0;
		this.focusDrawn = false;
	}
}
