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

import java.util.ArrayList;

import javax.microedition.media.control.VideoControl;

/**
 * Simulation player to be able to simulate recording video on microemu.
 * 
 * @author Rainer Burgstaller
 */
public class VideoCapturePlayer implements Player {
	private final Object lockObject = new Object();

	ArrayList m_listeners = new ArrayList();
	private int m_state = UNREALIZED;
	private VideoCaptureControl m_videoControl;
	private String m_locator;

	public VideoCapturePlayer(String locator) {
		m_locator = locator;
	}

	public void addPlayerListener(PlayerListener playerListener) {
		synchronized (this.lockObject) {
		this.m_listeners.add(playerListener);
		}
	}

	public void close() {
		synchronized (this.lockObject) {
		this.deallocate();
		this.m_state = CLOSED;
		this.notifyListeners(PlayerListener.CLOSED, null);
		}
	}

	public void deallocate() {
		synchronized (this.lockObject) {
		if (this.m_state == STARTED) {
			try {
				this.stop();
			} catch (MediaException e) {
				// TODO Auto-generated catch block
				e.printStackTrace();
			}
		}
		if (this.m_state == PREFETCHED) {
			this.m_state = REALIZED;
		} else if (this.m_state == REALIZED) {
			this.m_state = UNREALIZED;
		}
		}
	}

	public String getContentType() {
		this.ensureNotClosed();
		return "video/mpeg";
	}

	public long getDuration() {
		this.ensureNotClosed();
		return TIME_UNKNOWN;
	}

	public long getMediaTime() {
		this.ensureNotClosed();
		return TIME_UNKNOWN;
	}

	public int getState() {
		synchronized (this.lockObject) {
		return this.m_state;
		}
	}

	public void prefetch() throws MediaException {
		synchronized (this.lockObject) {
		this.ensureNotClosed();
		if (this.m_state == UNREALIZED) {
			this.realize();
		}
		if (this.m_state > PREFETCHED) {
			return;
		}
		this.m_state = PREFETCHED;
		}
	}

	private void ensureNotClosed() {
		synchronized (this.lockObject) {
		if (this.m_state == CLOSED) {
			throw new IllegalStateException("Cannot call method on a closed player.");
		}
		}
	}

	public void realize() throws MediaException {
		synchronized (this.lockObject) {
		this.ensureNotClosed();
		if (this.m_state >= REALIZED) {
			return;
		}
		this.m_state = REALIZED;
		}
	}

	public void removePlayerListener(PlayerListener playerListener) {
		synchronized (this.lockObject) {
		this.m_listeners.remove(playerListener);
		}
	}

	public void setLoopCount(int count) {
		this.ensureNotClosed();
	}

	public long setMediaTime(long now) throws MediaException {
		throw new MediaException("Seeking is not supported by video capture player");
	}

	public void start() throws MediaException {
		synchronized (this.lockObject) {
		this.ensureNotClosed();
		if (this.m_state > PREFETCHED) {
			this.prefetch();
		}
		if (this.m_state == STARTED) {
			return;
		}
		this.m_state = STARTED;
		this.notifyListeners(PlayerListener.STARTED, new Long(0));
		if (this.m_videoControl != null) {
			this.m_videoControl.startVideo();
		}
		}
	}

	private void notifyListeners(String event, Object eventData) {
		synchronized (this.lockObject) {
		for (int i = 0; i < this.m_listeners.size(); i++) {
			((PlayerListener) this.m_listeners.get(i)).playerUpdate(this, event, eventData);
		}
		}
	}

	public void stop() throws MediaException {
		synchronized (this.lockObject) {
		this.ensureNotClosed();
		if (this.m_state <= REALIZED) {
			throw new IllegalStateException("Cannot stop an unrealized player.");
		}
		if (this.m_state == PREFETCHED) {
			return;
		}
		this.m_state = PREFETCHED;
		if (this.m_videoControl != null) {
			this.m_videoControl.stopVideo();
		}
		this.notifyListeners(PlayerListener.STOPPED, new Long(0));
		}
	}

	public Control getControl(String controlType) {
		this.ensureNotClosed();
		if ("VideoControl".equals(controlType) || VideoControl.class.getName().equals(controlType)) {
			return this.getVideoControl();
		}
		return null;
	}

	private Control getVideoControl() {
		synchronized (this.lockObject) {
		if (this.m_videoControl == null) {
			this.m_videoControl = new VideoCaptureControl(this, this.m_locator);
		}
		return this.m_videoControl;
		}
	}

	public Control[] getControls() {
		this.ensureNotClosed();
		return new Control[] { this.getVideoControl() };
	}

   public TimeBase getTimeBase()
   {
       return null;
   }

   public void setTimeBase(TimeBase timeBase)
       throws MediaException
   {
   }
}
