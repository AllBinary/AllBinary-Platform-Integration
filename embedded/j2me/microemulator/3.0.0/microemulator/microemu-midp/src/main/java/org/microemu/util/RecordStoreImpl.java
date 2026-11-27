/*
 *  MicroEmulator
 *  Copyright (C) 2001-2005 Bartek Teodorczyk <barteo@barteo.net>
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

package org.microemu.util;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Enumeration;
import java.util.Hashtable;
import java.util.Vector;

import javax.microedition.rms.InvalidRecordIDException;
import javax.microedition.rms.RecordComparator;
import javax.microedition.rms.RecordEnumeration;
import javax.microedition.rms.RecordFilter;
import javax.microedition.rms.RecordListener;
import javax.microedition.rms.RecordStore;
import javax.microedition.rms.RecordStoreException;
import javax.microedition.rms.RecordStoreFullException;
import javax.microedition.rms.RecordStoreNotOpenException;
import org.allbinary.logic.communication.log.PreLogUtil;
import org.allbinary.string.CommonStrings;

import org.microemu.RecordStoreManager;


public class RecordStoreImpl extends RecordStore
{
	private static final byte[] fileIdentifier = { 0x4d, 0x49, 0x44, 0x52, 0x4d, 0x53 };
	
	private static final byte versionMajor = 0x03;
	
	private static final byte versionMinor = 0x00;
	
	private int lastRecordId = 0;
	
	private int size = 0;
	
	private Hashtable records = new Hashtable();
	
	private String recordStoreName;

	private int version = 0;
	
	private long lastModified = 0;
	
	private transient boolean open;

	private transient RecordStoreManager recordStoreManager;

	private transient Vector recordListeners = new Vector();


	public RecordStoreImpl(RecordStoreManager recordStoreManager, String recordStoreName) 
	{
		this.recordStoreManager = recordStoreManager;
		if (recordStoreName.length() <= 32) {
			this.recordStoreName = recordStoreName;			
		} else {
			this.recordStoreName = recordStoreName.substring(0, 32);			
		}
		this.open = false;
	}
	
	
	public RecordStoreImpl(RecordStoreManager recordStoreManager) 
			throws IOException
	{
		this.recordStoreManager = recordStoreManager;
	}
		
	
	public int readHeader(DataInputStream dis)
			throws IOException
	{
		for (int i = 0; i < fileIdentifier.length; i++) {
			if (dis.read() != RecordStoreImpl.fileIdentifier[i]) {
				throw new IOException();
			}
		}
		dis.read(); // Major version number
		dis.read(); // Minor version number
		dis.read(); // Encrypted flag
		
		recordStoreName = dis.readUTF();
		this.lastModified = dis.readLong();
		version = dis.readInt();
		dis.readInt(); // TODO AuthMode
		dis.readByte(); // TODO Writable
		size = dis.readInt();
		
		return size;
	}
	
	
	public void readRecord(DataInputStream dis)
			throws IOException
	{
		int recordId = dis.readInt();
		if (recordId > this.lastRecordId) {
			this.lastRecordId = recordId;
		}
		dis.readInt(); // TODO Tag
		int length = dis.readInt();
        if (length < 0 || length > dis.available()) {
            throw new IOException("Invalid record payload length");
        }
        byte[] data = new byte[length];
        for (int offset = 0; offset < length; offset++) {
            data[offset] = dis.readByte();
        }
		this.records.put(new Integer(recordId), data);
	}
	
	
	public void writeHeader(DataOutputStream dos) 
			throws IOException
	{
		dos.write(fileIdentifier);
		dos.write(versionMajor);
		dos.write(versionMinor);
		dos.write(0); // Encrypted flag
		
		dos.writeUTF(recordStoreName);
		dos.writeLong(this.lastModified);
		dos.writeInt(this.version);
		dos.writeInt(0); // TODO AuthMode
		dos.writeByte(0); // TODO Writable
		dos.writeInt(size);		
	}


	public void writeRecord(DataOutputStream dos, int recordId) 
			throws IOException
	{
		dos.writeInt(recordId);
		dos.writeInt(0); // TODO Tag
		try {
			byte[] data = this.getRecord(recordId);
			if (data == null) {
				dos.writeInt(0);
			} else {
				dos.writeInt(data.length);
				dos.write(data);
			}
		} catch (RecordStoreException e) {
			throw new IOException();
		}
	}

	
	public boolean isOpen() 
	{
		return this.open;
	}


	public void setOpen(boolean open) 
	{
		this.open = open;
	}
	
	
        @Override
    public void closeRecordStore() 
			throws RecordStoreNotOpenException, RecordStoreException
	{
		if (!this.open) {
		    throw new RecordStoreNotOpenException();
		}
		
		if (this.recordListeners != null) {
			this.recordListeners.removeAllElements();
		}	
		this.recordStoreManager.fireRecordStoreListener(ExtendedRecordListener.RECORDSTORE_CLOSE, this.getName());

		this.records.clear();
		
		this.open = false;		
	}

    
    @Override
	public String getName()
			throws RecordStoreNotOpenException
	{
		if (!this.open) {
		    throw new RecordStoreNotOpenException();
		}

		return this.recordStoreName;
	}
    
	
        @Override
    public int getVersion() 
			throws RecordStoreNotOpenException
	{
		if (!this.open) {
		    throw new RecordStoreNotOpenException();
		}
		
		synchronized (this) {
		    return this.version;
		}
	}


    @Override
    public int getNumRecords() 
			throws RecordStoreNotOpenException
	{
		if (!this.open) {
		    throw new RecordStoreNotOpenException();
		}
		
		return this.size;
	}


    @Override
    public int getSize()
			throws RecordStoreNotOpenException
	{
		if (!this.open) {
		    throw new RecordStoreNotOpenException();
		}
		
		// TODO include size overhead such as the data structures used to hold the state of the record store
		
		// Preload all records
		this.enumerateRecords(null, null, false);
		
		int result = 0;
		Enumeration keys = this.records.keys();
		while (keys.hasMoreElements()) {
			int key = ((Integer) keys.nextElement()).intValue();
			try {
			    byte[] data = this.getRecord(key);
			    if (data != null) {
			        result += data.length;
			    }
			} catch (RecordStoreException e) {
                            final CommonStrings commonStrings = CommonStrings.getInstance();
                            PreLogUtil.putOE(commonStrings.EXCEPTION, this, commonStrings.EXCEPTION, e);
			}
		}
		return result;
	}


    @Override
    public int getSizeAvailable()
			throws RecordStoreNotOpenException
	{
		if (!this.open) {
		    throw new RecordStoreNotOpenException();
		}
		
		return this.recordStoreManager.getSizeAvailable(this); 
	}


    @Override
    public long getLastModified() 
			throws RecordStoreNotOpenException
	{
		if (!this.open) {
		    throw new RecordStoreNotOpenException();
		}
		
		synchronized (this) {
		    return this.lastModified;
		}
	}


    @Override
    public void addRecordListener(RecordListener listener)
    {
        if (!this.recordListeners.contains(listener)) {
            this.recordListeners.addElement(listener);
        }
    }
	
	@Override
    public void removeRecordListener(RecordListener listener)
    {
        this.recordListeners.removeElement(listener);
    }
	
	
    @Override
    public int getNextRecordID() 
			throws RecordStoreNotOpenException, RecordStoreException
	{
		if (!this.open) {
		    throw new RecordStoreNotOpenException();
		}
		
		// lastRecordId needs to hold correct number, all records have to be preloaded
		this.enumerateRecords(null, null, false);

		synchronized (this) {
		    return this.lastRecordId + 1;
		}
	}

    @Override
    public int addRecord(byte[] data, int offset, int numBytes)
    		throws RecordStoreNotOpenException, RecordStoreException, RecordStoreFullException
	{
		if (!this.open) {
		    throw new RecordStoreNotOpenException();
		}
		if (data == null && numBytes > 0) {
		    throw new NullPointerException();
		}
		if (numBytes > this.recordStoreManager.getSizeAvailable(this)) {
			throw new RecordStoreFullException();
		}		
		
		// lastRecordId needs to hold correct number, all records have to be preloaded
		this.enumerateRecords(null, null, false);
		
		byte[] recordData = new byte[numBytes];
		if (data != null) {
		    System.arraycopy(data, offset, recordData, 0, numBytes);
		}
		
		int nextRecordID = this.getNextRecordID();
		synchronized (this) {
		    this.records.put(new Integer(nextRecordID), recordData);
		    this.version++;
		    this.lastModified = System.currentTimeMillis();
		    this.lastRecordId++;
		    this.size++;
		}
		
        this.recordStoreManager.saveRecord(this, nextRecordID);
		
		fireRecordListener(ExtendedRecordListener.RECORD_ADD, nextRecordID);
		
		return nextRecordID;
	}


    @Override
    public void deleteRecord(int recordId) 
			throws RecordStoreNotOpenException, InvalidRecordIDException, RecordStoreException
	{
		if (!this.open) {
		    throw new RecordStoreNotOpenException();
		}
		
		synchronized (this) {
			// throws InvalidRecordIDException when no record found
			this.getRecord(recordId);
		    this.records.remove(new Integer(recordId));
		    this.version++;
		    this.lastModified = System.currentTimeMillis();
		    this.size--;
		}
		
        this.recordStoreManager.deleteRecord(this, recordId);
		
		this.fireRecordListener(ExtendedRecordListener.RECORD_DELETE, recordId);
	}

    @Override
    public int getRecordSize(int recordId) 
			throws RecordStoreNotOpenException, InvalidRecordIDException, RecordStoreException
	{
		if (!this.open) {
		    throw new RecordStoreNotOpenException();
		}
		
		synchronized (this) {
		    byte[] data = (byte[]) this.records.get(new Integer(recordId));
		    if (data == null) {
		    	this.recordStoreManager.loadRecord(this, recordId);
		    	data = (byte[]) this.records.get(new Integer(recordId));
		    	if (data == null) {
		    		throw new InvalidRecordIDException();
		    	}
		    }
		
		    return data.length;
		}
	}


    @Override
    public int getRecord(int recordId, byte[] buffer, int offset)
    		throws RecordStoreNotOpenException, InvalidRecordIDException, RecordStoreException
	{
		int recordSize;
		synchronized (this) {
		    recordSize = this.getRecordSize(recordId);
		    System.arraycopy(this.records.get(new Integer(recordId)), 0, buffer, offset, recordSize);
		}
		
		this.fireRecordListener(ExtendedRecordListener.RECORD_READ, recordId);
		
		return recordSize;
	}

    @Override
    public byte[] getRecord(int recordId) 
			throws RecordStoreNotOpenException, InvalidRecordIDException, RecordStoreException
	{
		if (!this.open) {
		    throw new RecordStoreNotOpenException();
		}

		byte[] data;
		
		synchronized (this) {
		    data = new byte[this.getRecordSize(recordId)];
		    this.getRecord(recordId, data, 0);
		}
		
		return data.length < 1 ? null : data;
	}

    @Override
    public void setRecord(int recordId, byte[] newData, int offset, int numBytes)
    		throws RecordStoreNotOpenException, InvalidRecordIDException, RecordStoreException, RecordStoreFullException
	{
		if (!this.open) {
		    throw new RecordStoreNotOpenException();
		}
		
		// FIXME fixit
		if (numBytes > this.recordStoreManager.getSizeAvailable(this)) {
			throw new RecordStoreFullException();
		}		

		byte[] recordData = new byte[numBytes];
		System.arraycopy(newData, offset, recordData, 0, numBytes);
		
		synchronized (this) {
			// throws InvalidRecordIDException when no record found
			this.getRecord(recordId);
		    this.records.put(new Integer(recordId), recordData);
		    this.version++;
		    this.lastModified = System.currentTimeMillis();
		}
		
        this.recordStoreManager.saveRecord(this, recordId);
		
		this.fireRecordListener(ExtendedRecordListener.RECORD_CHANGE, recordId);
	}

    @Override
    public RecordEnumeration enumerateRecords(RecordFilter filter, RecordComparator comparator, boolean keepUpdated)
    		throws RecordStoreNotOpenException
	{
		if (!this.open) {
		    throw new RecordStoreNotOpenException();
		}
		
		return new RecordEnumerationImpl(this, filter, comparator, keepUpdated);
	}
    
    
    public int getHeaderSize() 
    {
    	// TODO fixit
    	return this.recordStoreName.length() + 4 + 8 + 4;
    }
    
    
    public int getRecordHeaderSize()
    {
    	return 4 + 4;
    }


    private void fireRecordListener(int type, int recordId)
    {
    	long timestamp = System.currentTimeMillis();
    	
    	if (this.recordListeners != null) { 
	        for (Enumeration e = this.recordListeners.elements(); e.hasMoreElements();) {
	        	RecordListener l = (RecordListener) e.nextElement();
	        	if (l instanceof ExtendedRecordListener) {
	        		((ExtendedRecordListener) l).recordEvent(type, timestamp, this, recordId);
	        	} else {
	        		switch (type) {
	        		case ExtendedRecordListener.RECORD_ADD:
	        			l.recordAdded(this, recordId);
	        			break;
	        		case ExtendedRecordListener.RECORD_CHANGE:
	        			l.recordChanged(this, recordId);
	        			break;
	        		case ExtendedRecordListener.RECORD_DELETE:
	        			l.recordDeleted(this, recordId);
	        		}
	        	}            
	        }
    	}
    }
                
}
