package org.apache.xmlrpc;

/*
 * The Apache Software License, Version 1.1
 *
 *
 * Copyright (c) 2001 The Apache Software Foundation.  All rights
 * reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions
 * are met:
 *
 * 1. Redistributions of source code must retain the above copyright
 *    notice, this list of conditions and the following disclaimer.
 *
 * 2. Redistributions in binary form must reproduce the above copyright
 *    notice, this list of conditions and the following disclaimer in
 *    the documentation and/or other materials provided with the
 *    distribution.
 *
 * 3. The end-user documentation included with the redistribution,
 *    if any, must include the following acknowledgment:
 *       "This product includes software developed by the
 *        Apache Software Foundation (http://www.apache.org/)."
 *    Alternately, this acknowledgment may appear in the software itself,
 *    if and wherever such third-party acknowledgments normally appear.
 *
 * 4. The names "XML-RPC" and "Apache Software Foundation" must
 *    not be used to endorse or promote products derived from this
 *    software without prior written permission. For written
 *    permission, please contact apache@apache.org.
 *
 * 5. Products derived from this software may not be called "Apache",
 *    nor may "Apache" appear in their name, without prior written
 *    permission of the Apache Software Foundation.
 *
 * THIS SOFTWARE IS PROVIDED ``AS IS'' AND ANY EXPRESSED OR IMPLIED
 * WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED WARRANTIES
 * OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED.  IN NO EVENT SHALL THE APACHE SOFTWARE FOUNDATION OR
 * ITS CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL,
 * SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT
 * LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF
 * USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND
 * ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY,
 * OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT
 * OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF
 * SUCH DAMAGE.
 * ====================================================================
 *
 * This software consists of voluntary contributions made by many
 * individuals on behalf of the Apache Software Foundation.  For more
 * information on the Apache Software Foundation, please see
 * <http://www.apache.org/>.
 */

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 *
 * @author <a href="mailto:hannes@apache.org">Hannes Wallnoefer</a>
 * @version $Id: ServerInputStream.java,v 1.3 2002/03/20 15:11:03 mpoeschl Exp $
 */
class ServerInputStream extends InputStream
{
        private final Object lockObject = new Object();

    // bytes remaining to be read from the input stream. This is
    // initialized from CONTENT_LENGTH (or getContentLength()).
    // This is used in order to correctly return a -1 when all the
    // data POSTed was read. If this is left to -1, content length is
    // assumed as unknown and the standard InputStream methods will be used
        private long available = -1L;
    private long markedAvailable = 0L;


    private BufferedInputStream inputStream;

    /**
     *
     * @param inputStream
     * @param available
     */
    public ServerInputStream(BufferedInputStream inputStream, int available)
    {
        this.inputStream = inputStream;
                this.available = (long) available;

    }

    /**
     *
     * @return
     * @throws IOException
     */
    @Override
    public int read() throws IOException
    {
        if (this.available > 0)
        {
            this.available--;
            return this.inputStream.read();
        }
        else if (this.available == -1L)
        {
            return this.inputStream.read ();
        }
        return -1;
    }

    /**
     *
     * @param b
     * @return
     * @throws IOException
     */
    @Override
    public int read(byte b[]) throws IOException
    {
        return this.read(b, 0, b.length);
    }

    /**
     *
     * @param b
     * @param off
     * @param len
     * @return
     * @throws IOException
     */
    @Override
    public int read(byte b[], int off, int len) throws IOException
    {
        if (this.available > 0)
        {
            if (len > this.available)
            {
                // shrink len
                len = (int) this.available;
            }
            int read = this.inputStream.read(b, off, len);
            if (read != -1)
            {
                this.available -= read;
            }
            else
            {
                                this.available = -1L;

            }
            return read;
        }
        else if (this.available == -1L)
        {
            return this.inputStream.read(b, off, len);
        }
        return -1;
    }

    /**
     *
     * @param n
     * @return
     * @throws IOException
     */
    @Override
    public long skip(long n) throws IOException
    {
        long skip = this.inputStream.skip(n);
        if (this.available > 0)
        {
            this.available -= skip;
        }
        return skip;
    }

    /**
     *
     * @param readlimit
     */
    @Override
    public void mark(int readlimit)
    {
        this.inputStream.mark(readlimit);
        this.markedAvailable = this.available;
    }

    /**
     *
     * @throws IOException
     */
    @Override
    public void reset() throws IOException
    {
        synchronized (this.lockObject) {
        this.inputStream.reset();
        this.available = this.markedAvailable;
        }
    }

    /**
     *
     * @return
     */
    @Override
    public boolean markSupported()
    {
        return true;
    }
}
