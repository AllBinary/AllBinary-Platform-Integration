/*
 *  MicroEmulator
 *  Copyright (C) 2006 Bartek Teodorczyk <barteo@barteo.net>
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
import org.allbinary.logic.communication.log.PreLogUtil;
import org.allbinary.string.CommonStrings;
import org.allbinary.thread.SynchObject;

import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Font;

public class SwtTrueTypeFont implements SwtFont {
	private final SynchObject lockObject = new SynchObject();

	private URL url;
	
	private String style;
	
	private int size;
	
	private boolean antialiasing;
	
	private boolean initialized;
	
	private Font font;

	public SwtTrueTypeFont(URL url, String style, int size, boolean antialiasing) {
		this.url = url;
		this.style = style.toLowerCase();
		this.size = size;
		this.antialiasing = antialiasing;
		
		this.initialized = false;
	}

	public void setAntialiasing(boolean antialiasing) {
		if (this.antialiasing != antialiasing) {
			this.antialiasing = antialiasing;
			this.initialized = false;
		}
	}

	public Font getFont() {
		this.checkInitialized();

		return this.font;
	}

	private void checkInitialized() {
		synchronized (this.lockObject) {
		if (!this.initialized) {
			int swtStyle = 0;
			if (this.style.indexOf("plain") != -1) {
				swtStyle |= SWT.NORMAL;
			}
			if (this.style.indexOf("bold") != -1) {
				swtStyle |= SWT.BOLD;
			}
			if (this.style.indexOf("italic") != -1) {
				swtStyle |= SWT.ITALIC;
			}
			if (this.style.indexOf("underlined") != -1) {
				// TODO underlined style not implemented
			}

//			font = SwtDeviceComponent.getFont(name, size, swtStyle, antialiasing);
			this.initialized = true;
			try {
				throw new RuntimeException(CommonStrings.getInstance().NOT_IMPLEMENTED);
			} catch (RuntimeException ex) {
                            final CommonStrings commonStrings = CommonStrings.getInstance();
                            PreLogUtil.putOE(commonStrings.EXCEPTION, this, commonStrings.EXCEPTION, ex);
				throw ex;
			}
		}
		}
	}

	public int charWidth(char ch) {
		try {
			throw new RuntimeException(CommonStrings.getInstance().NOT_IMPLEMENTED);
		} catch (RuntimeException ex) {
                    final CommonStrings commonStrings = CommonStrings.getInstance();
                    PreLogUtil.putOE(commonStrings.EXCEPTION, this, commonStrings.EXCEPTION, ex);
			throw ex;
		}
	}

	public int charsWidth(char[] ch, int offset, int length) {
		try {
			throw new RuntimeException(CommonStrings.getInstance().NOT_IMPLEMENTED);
		} catch (RuntimeException ex) {
                    final CommonStrings commonStrings = CommonStrings.getInstance();
                    PreLogUtil.putOE(commonStrings.EXCEPTION, this, commonStrings.EXCEPTION, ex);
			throw ex;
		}
	}

	public int getBaselinePosition() {
		try {
			throw new RuntimeException(CommonStrings.getInstance().NOT_IMPLEMENTED);
		} catch (RuntimeException ex) {
                    final CommonStrings commonStrings = CommonStrings.getInstance();
                    PreLogUtil.putOE(commonStrings.EXCEPTION, this, commonStrings.EXCEPTION, ex);
			throw ex;
		}
	}

	public int getHeight() {
		try {
			throw new RuntimeException(CommonStrings.getInstance().NOT_IMPLEMENTED);
		} catch (RuntimeException ex) {
                    final CommonStrings commonStrings = CommonStrings.getInstance();
                    PreLogUtil.putOE(commonStrings.EXCEPTION, this, commonStrings.EXCEPTION, ex);
			throw ex;
		}
	}

	public int stringWidth(String str) {
		try {
			throw new RuntimeException(CommonStrings.getInstance().NOT_IMPLEMENTED);
		} catch (RuntimeException ex) {
                    final CommonStrings commonStrings = CommonStrings.getInstance();
                    PreLogUtil.putOE(commonStrings.EXCEPTION, this, commonStrings.EXCEPTION, ex);
			throw ex;
		}
	}

}
