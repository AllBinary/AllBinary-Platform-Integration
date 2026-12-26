/*
* AllBinary Open License Version 1
* Copyright (c) 2011
* 
* By agreeing to this license you and any business entity you represent are
* legally bound to the AllBinary Open License Version 1 legal agreement.
* 
* You may obtain the AllBinary Open License Version 1 legal agreement from
* AllBinary or the root directory of AllBinary's AllBinary Platform repository.
* 
* Created By: Travis Berthelot
* 
*/
package org.allbinary.thread;

import java.util.ArrayList;
import org.allbinary.logic.string.StringMaker;

public class EmuThreadPool
{
    protected final Object lockObject = new Object();

    //protected final LogUtil logUtil = LogUtil.getInstance();

    //protected final CommonStrings commonStrings = CommonStrings.getInstance();

    protected final String START_TASK = "Started Task: ";
    protected final String COMPLETE_TASK = "Completed Task: ";
    
    private boolean isAlive;
    private ArrayList taskQueue;
    private int threadID;
    private int numThreads;
    //private static int threadPoolID;

    public EmuThreadPool(int numThreads)
    {
        this.numThreads = numThreads;
    }

    public void init()
    {
        if (!this.isAlive)
        {
            this.isAlive = true;

            this.taskQueue = new ArrayList();
            for (int i = 0; i < this.numThreads; i++)
            {
                new DisplayPooledThread().start();
            }
        }
    }

    public void runTask(Runnable task)
    {
        synchronized (this.lockObject) {
        if (!this.isAlive)
        {
            this.init();
            //throw new IllegalStateException();
        }
        if (task != null)
        {

            //logUtil.putF("Add: ").append(task, this, "runTask");
            //PreLogUtil.put("Add: ").append(task, this, "runTask");

            this.taskQueue.add(task);
            this.lockObject.notify();
        }
        }
    }

    protected Runnable getTask()
            throws InterruptedException
    {
        synchronized (this.lockObject) {
        while (this.taskQueue.size() == 0)
        {
            if (!this.isAlive)
            {
                return null;
            }
            this.lockObject.wait();
        }
        return (Runnable) this.taskQueue.remove(0);
        }
    }

    public void close()
    {
        synchronized (this.lockObject) {
        if (this.isAlive)
        {
            this.isAlive = false;
            this.taskQueue.clear();
            //interrupt();
        }
        }
    }

    public void join()
    {

        synchronized (this.lockObject)
        {
            this.isAlive = false;
            this.lockObject.notifyAll();
        }

        /*
        Thread[] threads = new Thread[MAX];
        int count = threads.length;
        for (int i = 0; i < count; i++) {
        try {
        threads[i].join();
        } catch (InterruptedException ex) {
        }
        }
         */
    }

    public boolean isBusy()
    {
        if (this.taskQueue.size() > 0)
        {
            return true;
        }

        if (this.runningTask)
        {
            return true;
        }
        return false;
    }

    protected void threadStarted()
    {
    }

    protected void threadStopped()
    {
        if (this.numThreads == 1)
        {
            this.isAlive = false;
        }
    }

    protected void startTask(Runnable task)
    {
    }

    protected void completedTask(Runnable task)
    {
    }

    private boolean runningTask;

    private class DisplayPooledThread extends Thread
    {

        private static final String ROOT_NAME = "-PooledThread-";
        
        public DisplayPooledThread()
        {
            //super(ThreadPool.this, 
            super(new StringMaker().append(EmuThreadPool.this.toString()).append(ROOT_NAME).appendint(threadID++).toString());
            //this.setDaemon(true);
        }

        private final String INTERRUPT_EXCEPTION = "Exit InterruptedException";

        public void run()
        {

            threadStarted();

            while (true)
            //while (!isInterrupted())
            {

                Runnable task = null;
                try
                {
                    task = getTask();
                    //System.out.println(task + " with Thread: " + this.toString());
                    //logUtil.putF(task + " with Thread: " + this.toString(), this, commonStrings.RUN);
                    runningTask = true;

                    startTask(task);

                } catch (InterruptedException ex)
                {
                    ex.printStackTrace();
                    System.out.println(INTERRUPT_EXCEPTION);
                    //logUtil.putF(INTERRUPT_EXCEPTION, this, commonStrings.RUN);
                    break;
                }

                if (task == null)
                {
                    break;
                }
                /*
                else
                {
                PreLogUtil.put("Running: ").append(task, this, commonStrings.RUN);
                }
                 */

                try
                {
                    task.run();
                    completedTask(task);
                    runningTask = false;
                } catch (Exception e)
                {
                    e.printStackTrace();
                    final String EXCEPTION_LABEL = "Exception: ";
                    System.out.println(new StringMaker().append(EXCEPTION_LABEL).append(task.toString()).toString());
                    //logUtil.put(new StringMaker().append(commonStrings.EXCEPTION_LABEL).append(task).toString(), this, commonStrings.RUN, e);
                }
            }

            threadStopped();
        }
    }
}
