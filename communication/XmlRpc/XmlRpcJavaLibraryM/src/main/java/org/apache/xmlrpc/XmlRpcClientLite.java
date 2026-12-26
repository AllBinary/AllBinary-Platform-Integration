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
import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.net.Socket;
import java.net.URL;
import java.util.EmptyStackException;
import java.util.StringTokenizer;
import org.allbinary.logic.string.StringMaker;

import org.allbinary.util.BasicArrayList;
import org.allbinary.util.BasicArrayListD;
import org.allbinary.logic.string.StringUtil;
import org.allbinary.string.CommonSeps;
import org.allbinary.util.ABHashtable;

/**
 * A multithreaded, reusable XML-RPC client object. This version uses a homegrown
 * HTTP client which can be quite a bit faster than java.net.URLConnection, especially
 * when used with XmlRpc.setKeepAlive(true).
 *
 * @author <a href="mailto:hannes@apache.org">Hannes Wallnoefer</a>
 * @version $Id: XmlRpcClientLite.java,v 1.9 2002/08/09 09:16:27 dlr Exp $
 */
public class XmlRpcClientLite extends XmlRpcClient
{


    /**
     * Construct a XML-RPC client with this URL.
     */
//    public XmlRpcClientLite (URL url)
//    {
//        super (url);
//    }

    /**
     * Construct a XML-RPC client for the URL represented by this String.
     */
    public XmlRpcClientLite (String url) throws MalformedURLException
    {
        super (url);
    }

    /**
     * Construct a XML-RPC client for the specified hostname and port.
     */
//    public XmlRpcClientLite (String hostname, int port)
//            throws MalformedURLException
//    {
//        super (hostname, port);
//    }

    /**
     *
     * @param async
     * @return
     * @throws IOException
     */
    @Override
    XmlRpcClient.Worker getWorker(boolean async) throws IOException
    {
        synchronized (this.lockObject) {
        try
        {
            XmlRpcClient.Worker w = (XmlRpcClient.Worker) this.pool.pop();
            if (async)
            {
                this.asyncWorkers += 1;
            }
            else
            {
                this.workers += 1;
            }
            return w;
        }
        catch (EmptyStackException x)
        {
            if (this.workers < XmlRpc.getMaxThreads())
            {
                if (async)
                {
                    this.asyncWorkers += 1;
                }
                else
                {
                    this.workers += 1;
                }
                return new LiteWorker();
            }
            throw new IOException("XML-RPC System overload");
        }
        }
    }

    /**
     *
     */
    class LiteWorker extends XmlRpcClient.Worker implements Runnable
    {
        HttpClient client = this.createHttpClient();

        private HttpClient createHttpClient()
        {
            try
            {
                return new HttpClient(XmlRpcClientLite.this.url);
            }
            catch (IOException exception)
            {
                throw new IllegalStateException(exception);
            }
        }

        /**
         *
         */
        public LiteWorker()
        {
            super();
        }

        /**
         *
         * @param method
         * @param params
         * @return
         * @throws XmlRpcException
         * @throws IOException
         */
        @Override
        Object execute(String method, BasicArrayList params)
                throws XmlRpcException, IOException
        {
            long now = System.currentTimeMillis();
            this.fault = false;
            try
            {
                if (this.buffer == null)
                {
                    this.buffer = new ByteArrayOutputStream();
                }
                else
                {
                    this.buffer.reset();
                }
                XmlWriter writer = new XmlWriter(this.buffer, XmlRpc.encodingP);
                this.writeRequest(writer, method, params);
                writer.flush();
                byte[] request = this.buffer.toByteArray();

                // and send it to the server
                InputStream inputStream = new ByteArrayInputStream(new byte[0]);

                // send request to the server and get an input stream
                // from which to read the response
                try
                {
                    inputStream = this.client.sendRequest(request);
                }
                catch (IOException iox)
                {
                    // if we get an exception while sending the request,
                    // and the connection is a keepalive connection, it may
                    // have been timed out by the server. Try again.
                    if (this.client.keepalive)
                    {
                        this.client.closeConnection();
                        this.client.initConnection();
                        inputStream = this.client.sendRequest(request);
                    }
                    else
                    {
                        throw iox;
                    }
                }

                // parse the response
                this.parse(inputStream);

                // client keepalive is always false if XmlRpc.keepalive is false
                if (!this.client.keepalive)
                {
                    this.client.closeConnection();
                    this.client = this.createHttpClient();
                }

                if (XmlRpc.debugP)
                {
                    System.out.println ("result = " + this.result);
                }

                // check for errors from the XML parser
                if (this.errorLevel == XmlRpc.FATAL)
                {
                    throw new Exception (this.errorMsg);
                }
            }
            catch (IOException iox)
            {
                // this is a lower level problem,  client could not talk to
                // server for some reason.
                throw iox;
            }
            catch (Exception x)
            {
                // same as above, but exception has to be converted to
                // IOException.
                if (XmlRpc.debugP)
                {
                    x.printStackTrace ();
                }

                String msg = x.getMessage ();
                if (msg == null || msg.length () == 0)
                {
                    msg = x.toString ();
                }
                throw new IOException (msg);
            }

            if (this.fault)
            {
                // this is an XML-RPC-level problem, i.e. the server reported an error.
                // throw an XmlRpcException.
                XmlRpcException exception = new XmlRpcException(0, "Server returned an invalid fault response.");

                try
                {
                    ABHashtable<Object, Object> f = (ABHashtable<Object, Object>) this.result;
                    String faultString = (String) f.get("faultString");
                    int faultCode = Integer.parseInt(
                            f.get("faultCode").toString());
                    exception = new XmlRpcException(faultCode,
                            faultString.trim());
                }
                catch (Exception x)
                {
                    throw new XmlRpcException(0,
                            "Server returned an invalid fault response.");
                }
                throw exception;
            }
            if (XmlRpc.debugP)
            {
                System.out.println ("Spent " + (System.currentTimeMillis()
                        - now) + " millis in request");
            }
            return this.result;
        }
    } // end of class Worker

    /**
     * A replacement for java.net.URLConnection, which seems very slow on
     * MS Java.
     */
    class HttpClient
    {
        String hostname;
        String host;
        int port;
        String uri;
        Socket socket = new Socket();
        BufferedOutputStream output = new BufferedOutputStream(new ByteArrayOutputStream());
        BufferedInputStream input = new BufferedInputStream(new ByteArrayInputStream(new byte[0]));
        boolean keepalive;
        byte[] buffer = new byte[2048];

        /**
         *
         * @param url
         * @throws IOException
         */
        public HttpClient(URL url) throws IOException
        {
            this.hostname = url.getHost();
            this.port = url.getPort();
            if (this.port < 1)
            {
                this.port = 80;
            }
            this.uri = url.getFile();
            if (this.uri == null || StringUtil.getInstance().EMPTY_STRING.equals(this.uri))
            {
                this.uri = CommonSeps.getInstance().FORWARD_SLASH;
            }
            this.host = this.port == 80 ? this.hostname : this.hostname + CommonSeps.getInstance().COLON + this.port;
            this.initConnection();
        }

        /**
         *
         * @throws IOException
         */
        protected void initConnection() throws IOException
        {
            this.socket = new Socket(this.hostname, this.port);
            this.output = new BufferedOutputStream(this.socket.getOutputStream());
            this.input = new BufferedInputStream(this.socket.getInputStream());
        }

        /**
         *
         */
        protected void closeConnection ()
        {
            try
            {
                this.socket.close();
            }
            catch (Exception ignore)
            {
            }
        }

        /**
         *
         * @param request
         * @return
         * @throws IOException
         */
        public InputStream sendRequest(final byte[] request) throws IOException
        {
            final StringMaker stringMaker = new StringMaker();
            String w = stringMaker.append("POST ").append(this.uri).append(" HTTP/1.0\r\n").toString();
            this.output.write(w.getBytes());
            stringMaker.delete(0, stringMaker.length());
            w = stringMaker.append("User-Agent: ").append(XmlRpc.version).append("\r\n").toString();
            this.output.write(w.getBytes());
            stringMaker.delete(0, stringMaker.length());
            w = stringMaker.append("Host: ").append(this.host).append("\r\n").toString();
            this.output.write(w.getBytes());
            if (XmlRpc.getKeepAlive())
            {
                this.output.write("Connection: Keep-Alive\r\n".getBytes());
            }
            this.output.write("Content-Type: text/xml\r\n".getBytes());
            if (XmlRpcClientLite.this.auth != null)
            {
                stringMaker.delete(0, stringMaker.length());
                w = stringMaker.append("Authorization: Basic ").append(XmlRpcClientLite.this.auth).append("\r\n").toString();
                this.output.write(w.getBytes());
            }
            stringMaker.delete(0, stringMaker.length());
            w = stringMaker.append("Content-Length: ").appendint(request.length).toString();            
            this.output.write(w.getBytes());
            this.output.write("\r\n\r\n".getBytes());
            this.output.write(request);
            this.output.flush();

            // start reading  server response headers
            String line = this.readLine();
            if (XmlRpc.debugP)
            {
                System.out.println(line);
            }
            int contentLength = -1;
            try
            {
                StringTokenizer tokens = new StringTokenizer(line);
                String httpversion = tokens.nextToken();
                String statusCode = tokens.nextToken();
                String statusMsg = tokens.nextToken("\n\r");
                this.keepalive = XmlRpc.getKeepAlive()
                        && "HTTP/1.1".equals(httpversion);
                if (! "200".equals(statusCode))
                {
                    throw new IOException("Unexpected Response from Server: "
                            + statusMsg);
                }
            }
            catch (IOException iox)
            {
                throw iox;
            }
            catch (Exception x)
            {
                // x.printStackTrace ();
                throw new IOException("Server returned invalid Response.");
            }
            do
            {
                line = this.readLine ();
                if (line != null)
                {
                    if (XmlRpc.debugP)
                    {
                        System.out.println(line);
                    }
                    line = line.toLowerCase();
                    if (line.startsWith("content-length:"))
                    {
                        contentLength = Integer.parseInt(
                                line.substring(15).trim());
                    }
                    if (line.startsWith("connection:"))
                    {
                        this.keepalive = XmlRpc.getKeepAlive()
                                && line.indexOf("keep-alive") > -1;
                    }
                }
            }
            while (line != null && ! line.equals(StringUtil.getInstance().EMPTY_STRING));
            return new ServerInputStream(this.input, contentLength);
        }

        /**
         *
         * @return
         * @throws IOException
         */
        private String readLine() throws IOException
        {
            if (this.buffer == null)
            {
                this.buffer = new byte[2048];
            }
            int next;
            int count = 0;
            while (true)
            {
                next = this.input.read();
                if (next < 0 || next == (int) '\n')
                {
                    break;
                }
                if (next != (int) '\r')
                {
                    this.buffer[count++] = (byte) next;
                }
                if (count >= this.buffer.length)
                {
                    throw new IOException ("HTTP Header too long");
                }
            }
            return new String(this.buffer, 0, count);
        }

        /**
         *
         * @throws Throwable
         */
        @Override
        protected void finalize() throws Throwable
        {
            this.closeConnection ();
        }
    }

    /**
     * Just for testing.
     */
    public static void main(String args[]) throws Exception
    {
        // XmlRpc.setDebug (true);
        try
        {
            String url = args[0];
            String method = args[1];
            XmlRpcClientLite client = new XmlRpcClientLite (url);
            BasicArrayList v = new BasicArrayListD();
            for (int i = 2; i < args.length; i++)
            {
                try
                {
                    v.add(new Integer(args[i]));
                }
                catch (NumberFormatException nfx)
                {
                    v.add(args[i]);
                }
            }
            // XmlRpc.setEncoding ("UTF-8");
            try
            {
                System.out.println(client.execute(method, v));
            }
            catch (Exception ex)
            {
                System.err.println("Error: " + ex.getMessage());
            }
        }
        catch (Exception x)
        {
            System.err.println(x);
            System.err.println("Usage: java org.apache.xmlrpc.XmlRpcClient "
                    + "<url> <method> <arg> ....");
            System.err.println("Arguments are sent as integers or strings.");
        }
    }
}
