/*******************************************************************************
 * Copyright (c) 2000, 2014 IBM Corporation and others.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License v1.0
 * which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v10.html
 *
 * Contributors:
 *     IBM Corporation - initial API and implementation
 *******************************************************************************/
package org.eclipse.swt.widgets;


import org.allbinary.logic.java.exception.ExceptionUtil;
import org.eclipse.swt.*;
import org.eclipse.swt.graphics.*;
import org.eclipse.swt.internal.Compatibility;

/**
 * Instances of this class provide synchronization support
 * for displays. A default instance is created automatically
 * for each display, and this instance is sufficient for almost
 * all applications.
 * <p>
 * <b>IMPORTANT:</b> Typical application code <em>never</em>
 * needs to deal with this class. It is provided only to
 * allow applications which require non-standard
 * synchronization behavior to plug in the support they
 * require. <em>Subclasses which override the methods in
 * this class must ensure that the superclass methods are
 * invoked in their implementations</em>
 * </p>
 *
 * @see Display#setSynchronizer
 * @see <a href="http://www.eclipse.org/swt/">Sample code and further information</a>
 */
public class Synchronizer {
	Display display;
	int messageCount;
	RunnableLock [] messages;
	Object messageLock = new Object ();
	Thread syncThread;
	static final int GROW_SIZE = 4;
	static final int MESSAGE_LIMIT = 64;

	//AllBinary: locks are kept after they run and reused so a per frame asyncExec or syncExec does not allocate.
	//asyncExec locks are freed by the UI thread after they run. syncExec locks are waited on by the calling thread, so
	//that thread frees them once it sees them done under the lock's monitor (the UI thread no longer touches them then).
	static final int FREE_LOCK_LIMIT = 8;
	final RunnableLock [] freeLocks = new RunnableLock [FREE_LOCK_LIMIT];
	int freeLockCount;

	//TEMPORARY CODE
	static final boolean IS_CARBON = "carbon".equals (SWT.getPlatform ());
	static final boolean IS_COCOA = "cocoa".equals (SWT.getPlatform ());
	static final boolean IS_GTK = "gtk".equals (SWT.getPlatform ());

/**
 * Constructs a new instance of this class.
 *
 * @param display the display to create the synchronizer on
 */
public Synchronizer (Display display) {
	this.display = display;
}

void addLast (RunnableLock lock) {
	boolean wake = false;
	synchronized (this.messageLock) {
		if (this.messages == null) this.messages = new RunnableLock [GROW_SIZE];
		if (this.messageCount == this.messages.length) {
			RunnableLock[] newMessages = new RunnableLock [this.messageCount + GROW_SIZE];
			System.arraycopy (this.messages, 0, newMessages, 0, messageCount);
			this.messages = newMessages;
		}
		this.messages [messageCount++] = lock;
		wake = messageCount == 1;
	}
	if (wake) this.display.wakeThread ();
}

/**
 * Causes the <code>run()</code> method of the runnable to
 * be invoked by the user-interface thread at the next
 * reasonable opportunity. The caller of this method continues
 * to run in parallel, and is not notified when the
 * runnable has completed.
 *
 * @param runnable code to run on the user-interface thread.
 *
 * @see #syncExec
 */
protected void asyncExec (Runnable runnable) {
	if (runnable == null) {
		//TEMPORARY CODE
		if (!(IS_CARBON || IS_GTK || IS_COCOA)) {
			this.display.wake ();
			return;
		}
	}
	addLast (getAsyncLock (runnable));
}

RunnableLock getAsyncLock (Runnable runnable) {
	return this.getLock (runnable, true);
}

//reusable: true when the UI thread frees the lock after it runs (asyncExec), false when the waiting thread does
RunnableLock getLock (Runnable runnable, boolean reusable) {
	RunnableLock lock = null;
	synchronized (this.freeLocks) {
		if (this.freeLockCount > 0) {
			lock = this.freeLocks [--this.freeLockCount];
			this.freeLocks [this.freeLockCount] = null;
		}
	}
	if (lock == null) {
		lock = new RunnableLock (runnable);
	} else {
		lock.runnable = runnable;
	}
	lock.reusable = reusable;
	return lock;
}

void freeAsyncLock (RunnableLock lock) {
	lock.runnable = null;
	lock.thread = null;
	lock.throwable = null;
	synchronized (this.freeLocks) {
		if (this.freeLockCount < FREE_LOCK_LIMIT) {
			this.freeLocks [this.freeLockCount++] = lock;
		}
	}
}

int getMessageCount () {
	synchronized (this.messageLock) {
		return messageCount;
	}
}

void releaseSynchronizer () {
	display = null;
	this.messages = null;
	this.messageLock = null;
	this.syncThread = null;
}

RunnableLock removeFirst () {
	synchronized (this.messageLock) {
		if (this.messageCount == 0) return null;
		RunnableLock lock = this.messages [0];
		System.arraycopy (messages, 1, messages, 0, --this.messageCount);
		messages [this.messageCount] = null;
		if (this.messageCount == 0) {
			if (messages.length > MESSAGE_LIMIT) messages = null;
		}
		return lock;
	}
}

boolean runAsyncMessages () {
	return runAsyncMessages (false);
}

boolean runAsyncMessages (boolean all) {
	boolean run = false;
	do {
		RunnableLock lock = removeFirst ();
		if (lock == null) return run;
		run = true;
		synchronized (lock) {
			this.syncThread = lock.thread;
			this.display.sendPreEvent(null);
			try {
				lock.run();
			} catch (Throwable t) {
				lock.throwable = t;
				SWT.error (SWT.ERROR_FAILED_EXEC, t);
			} finally {
				if (this.display != null && !this.display.isDisposed()) {
					this.display.sendPostEvent(null);
				}
				this.syncThread = null;
				lock.notifyAll ();
				if (lock.reusable) {
					this.freeAsyncLock (lock);
				}
			}
		}
	} while (all);
	return run;
}

/**
 * Causes the <code>run()</code> method of the runnable to
 * be invoked by the user-interface thread at the next
 * reasonable opportunity. The thread which calls this method
 * is suspended until the runnable completes.
 *
 * @param runnable code to run on the user-interface thread.
 *
 * @exception SWTException <ul>
 *    <li>ERROR_FAILED_EXEC - if an exception occurred when executing the runnable</li>
 * </ul>
 *
 * @see #asyncExec
 */
protected void syncExec (Runnable runnable) {
	RunnableLock lock = null;
	synchronized (Device.class) {
		if (this.display == null || this.display.isDisposed ()) SWT.error (SWT.ERROR_DEVICE_DISPOSED);
		if (!this.display.isValidThread ()) {
			if (runnable == null) {
				this.display.wake ();
				return;
			}
			lock = this.getLock (runnable, false);
			/*
			 * Only remember the syncThread for syncExec.
			 */
			lock.thread = Thread.currentThread();
			addLast (lock);
		}
	}
	if (lock == null) {
		if (runnable != null) {
			this.display.sendPreEvent(null);
			try {
				runnable.run();
			} finally {
				if (this.display != null && !this.display.isDisposed()) {
					this.display.sendPostEvent(null);
				}
			}
		}
		return;
	}
	synchronized (lock) {
		boolean interrupted = false;
		while (!lock.done ()) {
			try {
                            //System.out.println("wait: " + runnable);
				lock.wait ();
			} catch (InterruptedException e) {
                            final String message = ExceptionUtil.getInstance().getStackTrace(e); System.out.println("InterruptedException: " + message);
				interrupted = true;
			}
		}
                //System.out.println("resume: " + runnable);
		if (interrupted) {
			Compatibility.interrupt();
		}
		final Throwable throwable = lock.throwable;
		this.freeAsyncLock (lock);
		if (throwable != null) {
			SWT.error (SWT.ERROR_FAILED_EXEC, throwable);
		}
	}
}

}
