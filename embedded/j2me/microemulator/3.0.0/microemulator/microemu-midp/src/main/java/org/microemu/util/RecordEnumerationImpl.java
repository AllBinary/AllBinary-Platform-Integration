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

import java.util.Collections;
import java.util.Comparator;
import java.util.Vector;

import javax.microedition.rms.InvalidRecordIDException;
import javax.microedition.rms.RecordComparator;
import javax.microedition.rms.RecordEnumeration;
import javax.microedition.rms.RecordFilter;
import javax.microedition.rms.RecordListener;
import javax.microedition.rms.RecordStore;
import javax.microedition.rms.RecordStoreException;
import javax.microedition.rms.RecordStoreNotOpenException;
import org.allbinary.logic.communication.log.PreLogUtil;
import org.allbinary.string.CommonStrings;


public class RecordEnumerationImpl implements RecordEnumeration
{
	private RecordStoreImpl recordStoreImpl;
	private RecordFilter filter;
	private RecordComparator comparator;
	private boolean keepUpdated;

	private Vector enumerationRecords = new Vector();
	private int currentRecord;    
    
	private RecordListener recordListener = new RecordListener() 
    {

                @Override
		public void recordAdded(RecordStore recordStore, int recordId) {
			rebuild();
		}

                @Override
		public void recordChanged(RecordStore recordStore, int recordId) {
			rebuild();
		}

                @Override
		public void recordDeleted(RecordStore recordStore, int recordId) {
			rebuild();
		}
		
    };


    public RecordEnumerationImpl(RecordStoreImpl recordStoreImpl, RecordFilter filter, RecordComparator comparator, boolean keepUpdated)
    {
    	this.recordStoreImpl = recordStoreImpl;
        this.filter = filter;
        this.comparator = comparator;
        this.keepUpdated = keepUpdated;

        this.rebuild();

        if (keepUpdated) {
        	recordStoreImpl.addRecordListener(recordListener);
        }
    }

    @Override
    public int numRecords()
    {
        return this.enumerationRecords.size();
    }


    @Override
    public byte[] nextRecord() 
    		throws InvalidRecordIDException, RecordStoreNotOpenException, RecordStoreException
    {
        if (!this.recordStoreImpl.isOpen()) {
            throw new RecordStoreNotOpenException();
        }

        if (this.currentRecord >= numRecords()) {
            throw new InvalidRecordIDException();
        }

        byte[] result = ((EnumerationRecord) this.enumerationRecords.elementAt(this.currentRecord)).value;
        currentRecord++;

        return result;
    }


    @Override
    public int nextRecordId() 
    		throws InvalidRecordIDException
    {
        if (this.currentRecord >= numRecords()) {
            throw new InvalidRecordIDException();
        }

        int result = ((EnumerationRecord) this.enumerationRecords.elementAt(this.currentRecord)).recordId;
        currentRecord++;

        return result;
    }


    @Override
    public byte[] previousRecord() 
    		throws InvalidRecordIDException, RecordStoreNotOpenException, RecordStoreException
    {
        if (!this.recordStoreImpl.isOpen()) {
            throw new RecordStoreNotOpenException();
        }
        if (this.currentRecord < 0) {
            throw new InvalidRecordIDException();
        }

        this.currentRecord--;
        byte[] result = ((EnumerationRecord) this.enumerationRecords .elementAt(this.currentRecord)).value;

        return result;
    }


    @Override
    public int previousRecordId() 
    		throws InvalidRecordIDException
    {
        if (this.currentRecord < 0) {
            throw new InvalidRecordIDException();
        }

        this.currentRecord--;
        int result = ((EnumerationRecord) this.enumerationRecords.elementAt(this.currentRecord)).recordId;

        return result;
    }

    @Override
    public boolean hasNextElement()
    {
        if (this.currentRecord == numRecords()) {
            return false;
        } else {
            return true;
        }
    }

    @Override
    public boolean hasPreviousElement()
    {
        if (this.currentRecord == 0) {
            return false;
        } else {
            return true;
        }
    }

    @Override
    public void reset()
    {
        this.currentRecord = 0;
    }

    @Override
    public void rebuild()
    {
        this.enumerationRecords.removeAllElements();

        //
        // filter
        //
        synchronized (this.recordStoreImpl) {
			try {
				int recordId = 1;
				int i = 0;
				// Every added record raises the version, so no record id is higher than the version.
				// Without this limit a store with fewer records than its header says never ends the loop.
				final int highestRecordId = this.recordStoreImpl.getVersion();
				while (i < this.recordStoreImpl.getNumRecords() && recordId <= highestRecordId) {
					try {
			            byte[] data = this.recordStoreImpl.getRecord(recordId);
			            i++;
			            if (this.filter != null && !this.filter.matches(data)) {
			            	recordId++;
			                continue;
			            }
			            this.enumerationRecords.add(new EnumerationRecord(recordId, data));
					} catch (InvalidRecordIDException e) {
					}
					recordId++;
		        }
			} catch (RecordStoreException e) {
                            final CommonStrings commonStrings = CommonStrings.getInstance();
                            PreLogUtil.putOE(commonStrings.EXCEPTION, this, commonStrings.EXCEPTION, e);
			}
        }

        // 
        // sort
        //
		if (this.comparator != null) {
			Collections.sort(enumerationRecords, new Comparator() {

				public int compare(Object lhs, Object rhs) {

					int compare = comparator.compare(((EnumerationRecord) lhs).value,
					                                 ((EnumerationRecord) rhs).value);
					if (compare == RecordComparator.EQUIVALENT)
						return 0;
					else if (compare == RecordComparator.FOLLOWS)
						return 1;
					else
						return -1;

				}

			});
		}
    }

    @Override
    public void keepUpdated(boolean keepUpdated)
    {
        if (keepUpdated) {
            if (!this.keepUpdated) {
                this.rebuild();
                this.recordStoreImpl.addRecordListener(recordListener);
            }
        } else {
        	this.recordStoreImpl.removeRecordListener(recordListener);
        }

        this.keepUpdated = keepUpdated;
    }

    @Override
    public boolean isKeptUpdated()
    {
        return this.keepUpdated;
    }


    @Override
    public void destroy()
    {
    }


    class EnumerationRecord
    {
        int recordId;

        byte[] value;

        
        EnumerationRecord(int recordId, byte[] value)
        {
            this.recordId = recordId;
            this.value = value;
        }
    }    

}
