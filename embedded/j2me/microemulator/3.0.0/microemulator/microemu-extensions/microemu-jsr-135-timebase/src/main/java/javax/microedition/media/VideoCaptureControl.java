/**
 *  MicroEmulator
 *  Copyright (C) 2009 Rainer Burgstaller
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
 *  @version $Id: MicroEmulator.java 2183 2009-10-19 08:36:28Z barteo $
 */

package javax.microedition.media;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import static java.lang.Thread.sleep;

import javax.imageio.ImageIO;
import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import javax.microedition.media.control.VideoControl;
import static javax.microedition.media.control.VideoControl.USE_DIRECT_VIDEO;
import org.microemu.DisplayComponent;

import org.microemu.app.ui.DisplayRepaintListener;
import org.microemu.device.impl.DeviceImpl;
import org.microemu.device.platform.DisplayGraphicsFactory;

/**
 * Simulation video capture control that simulates capturing 
 * video within microemu
 * 
 * @author Rainer Burgstaller
 */
public class VideoCaptureControl implements VideoControl {
	private final Object lockObject = new Object();

	private int m_displayWidth = 160;
	private int m_displayHeight = 100;
	private int m_displayX = 0;
	private int m_displayY = 0;
	private int m_sourceWidth = 160;
	private int m_sourceHeight = 100;
	private Canvas m_canvas;
	private Player m_player;
	private boolean m_visible = false;
	private boolean m_started = false;
	private int m_frameCounter = 0;
	private RepaintThread m_repaintThread;
	
	private DisplayRepaintListener m_displayListener = new DisplayRepaintListener() {

		public void repaintInvoked(Object repaintObject) {
			Graphics g = DisplayGraphicsFactory.getInstance(repaintObject);
			
			m_frameCounter+=4;
			// stop early so that we can still see the white text
			if (m_frameCounter > 0xD0) {
				m_frameCounter = 0;
			}
			int x = m_displayX - g.getTranslateX();
			int y = m_displayY - g.getTranslateY();
			doPaint(g, x, y, m_displayWidth, m_displayHeight);
		}
		
	};
	
	/**
	 * creates a capture control.
	 * @param player the player object
	 * @param locator the locator that was used when creating the player.
	 * 
	 */
	public VideoCaptureControl(Player player, String locator) {
		this.m_player = player;
		// TODO we should parse the locator in order to setup the
		// original video size properly.
	}

	/* (non-Javadoc)
	 * @see javax.microedition.media.control.VideoControl#getDisplayHeight()
	 */
	public int getDisplayHeight() {
		return this.m_displayHeight;
	}

	/* (non-Javadoc)
	 * @see javax.microedition.media.control.VideoControl#getDisplayWidth()
	 */
	public int getDisplayWidth() {
		return this.m_displayHeight;
	}

	/* (non-Javadoc)
	 * @see javax.microedition.media.control.VideoControl#getDisplayX()
	 */
	public int getDisplayX() {
		return this.m_displayX;
	}

	/* (non-Javadoc)
	 * @see javax.microedition.media.control.VideoControl#getDisplayY()
	 */
	public int getDisplayY() {
		return this.m_displayY;
	}

	/* (non-Javadoc)
	 * @see javax.microedition.media.control.VideoControl#getSnapshot(java.lang.String)
	 */
	public byte[] getSnapshot(String s) throws MediaException {
		BufferedImage image = new BufferedImage(this.m_sourceWidth, m_sourceHeight, BufferedImage.TYPE_INT_ARGB);
		Image captureImage = Image.createImage(this.m_sourceWidth, m_sourceHeight);
		// paint the simulated video frame onto a bitmap
		this.doPaint(captureImage.getGraphics(), 0, 0, m_sourceWidth, 
				m_sourceHeight);
		int[] argb = new int[this.m_sourceWidth * m_sourceHeight];
		// now read the RGB array
		captureImage.getRGB(argb, 0, m_sourceWidth, 0, 0, m_sourceWidth, 
				m_sourceHeight);
		// paint it onto the BufferedImage which we need to convert to JPEG
		image.setRGB(0, 0, m_sourceWidth, m_sourceHeight, argb, 0, 
				m_sourceWidth);
		ByteArrayOutputStream bos = new ByteArrayOutputStream(argb.length * 4);
		try {
			// convert the image to JPEG
			ImageIO.write(image, "JPG", bos);
			return bos.toByteArray();
		} catch (IOException e) {
			// TODO Auto-generated catch block
			e.printStackTrace();
		} finally {
			try {
			    if (bos != null) {
			    	bos.close();
			    }
			} catch (Throwable e) {
				// ignore
			}
		}
		return null;
	}

	/* (non-Javadoc)
	 * @see javax.microedition.media.control.VideoControl#getSourceHeight()
	 */
	public int getSourceHeight() {
		return this.m_sourceHeight;
	}

	/* (non-Javadoc)
	 * @see javax.microedition.media.control.VideoControl#getSourceWidth()
	 */
	public int getSourceWidth() {
		return this.m_sourceWidth;
	}

	/* (non-Javadoc)
	 * @see javax.microedition.media.control.VideoControl#initDisplayMode(int, java.lang.Object)
	 */
	public Object initDisplayMode(int mode, Object obj) {
		if (mode != USE_DIRECT_VIDEO) {
			throw new IllegalArgumentException(
					"only USE_DIRECT_VIDEO supported for now, requested: " + mode);
		}
		Canvas canvas = (Canvas) obj;
		this.m_canvas = canvas;
		if (this.m_player.getState() == Player.STARTED) {
			this.startVideo();
		}
		return null;
	}

	/* (non-Javadoc)
	 * @see javax.microedition.media.control.VideoControl#setDisplayFullScreen(boolean)
	 */
	public void setDisplayFullScreen(boolean flag) throws MediaException {
		// TODO Auto-generated method stub

	}

	/* (non-Javadoc)
	 * @see javax.microedition.media.control.VideoControl#setDisplayLocation(int, int)
	 */
	public void setDisplayLocation(int x, int y) {
		this.m_displayX = x;
		this.m_displayY = y;
		this.repaintIfVisible();
	}

	/* (non-Javadoc)
	 * @see javax.microedition.media.control.VideoControl#setDisplaySize(int, int)
	 */
	public void setDisplaySize(int width, int height) throws MediaException {
		this.m_displayWidth = width;
		this.m_displayHeight = height;
		this.repaintIfVisible();
	}

	private void repaintIfVisible() {
		if (this.m_visible && this.m_started && this.m_canvas != null) {
			this.m_canvas.repaint();
		}
	}

	/* (non-Javadoc)
	 * @see javax.microedition.media.control.VideoControl#setVisible(boolean)
	 */
	public void setVisible(boolean flag) {
		this.m_visible = flag;
		if (this.m_repaintThread == null) {
			this.doStartVideo();
		}
	}

	void startVideo() {
		this.m_started = true;
		this.doStartVideo();
	}

	private void doStartVideo() {
		synchronized (this.lockObject) {
		if (this.m_started && this.m_visible && this.m_canvas != null) {
			final DisplayComponent dc = DeviceImpl.getEmulatorContext().getDisplayComponent();
			dc.addDisplayRepaintListener(m_displayListener);
			this.m_repaintThread = new RepaintThread();
			this.m_repaintThread.start();
		}
		}
	}

	void stopVideo() {
		this.m_started = false;
		this.doStopVideo();
	}

	private void doStopVideo() {
		synchronized (this.lockObject) {
		if (this.m_repaintThread != null) {
			this.m_repaintThread.stopRepaintThread();
			this.m_repaintThread = null;
		}
		if (this.m_started && this.m_visible) {
			return;
		}
		if (this.m_canvas != null) {
                        final DisplayComponent dc = DeviceImpl.getEmulatorContext().getDisplayComponent();
			dc.removeDisplayRepaintListener(m_displayListener);
			this.m_canvas.repaint();
		}
		}
	}

	private void doPaint(Graphics g, int x, int y, int width, int height) {
		g.setColor(m_frameCounter, m_frameCounter, m_frameCounter);
		g.fillRect(x, y, width, height);
		g.setColor(0xFF4040);
		g.drawRect(x, y, width, height);
		g.drawLine(x, y, x + width, y + height);
		g.drawLine(x + width, y, x, y + height);
		g.setColor(0xFFFFFF);
		g.drawString("Video:" + this.m_displayX + "," + this.m_displayY + "," + this.m_displayWidth + "," + this.m_displayHeight, x, y, Graphics.LEFT | Graphics.TOP);
	}

	private class RepaintThread extends Thread {
		private volatile boolean m_stopped = false;
		
		public void stopRepaintThread() {
			m_stopped = true;
		}
		public void run() {
			while (!this.m_stopped) {
				m_canvas.repaint(m_displayX, m_displayY, m_displayWidth, m_displayHeight);
				try {
					if (!this.m_stopped) {
						sleep(100);
					}
				} catch (InterruptedException e) {
					// TODO Auto-generated catch block
					e.printStackTrace();
				}
			}
		}
	}
}
