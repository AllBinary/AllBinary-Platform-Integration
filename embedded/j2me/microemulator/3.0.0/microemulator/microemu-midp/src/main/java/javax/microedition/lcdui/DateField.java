/*
 *  MicroEmulator
 *  Copyright (C) 2001 Bartek Teodorczyk <barteo@barteo.net>
 *  Copyright (C) 2005 Andres Navarro
 *
 *  This library is free software; you can redistribute it and/or
 *  modify it under the terms of the GNU Lesser General Public
 *  License as published by the Free Software Foundation; either
 *  version 2.1 of the License, or (at your option) any later version.
 *
 *  This library is distributed in the hope that it will be useful,
 *  but WITHOUT ANY WARRANTY; without even the implied warranty of
 *  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 *  Lesser General Public License for more details.
 *
 *  You should have received a copy of the GNU Lesser General Public
 *  License along with this library; if not, write to the Free Software
 *  Foundation, Inc., 59 Temple Place, Suite 330, Boston, MA  02111-1307  USA
 */
 
package javax.microedition.lcdui;

import java.util.TimeZone;
import java.util.Calendar;
import java.util.Date;
import org.allbinary.string.CommonSeps;

import org.microemu.device.DeviceFactory;
import org.microemu.device.ui.DateFieldUI;


public class DateField extends Item
{

  public static final int DATE = 1;
  public static final int TIME = 2;
  public static final int DATE_TIME = 3;
  
  Date date;
  Date time;
  String label;
  int mode;

  ChoiceGroup dateTime;
  DateCanvas dateCanvas;
  TimeCanvas timeCanvas;
	static Command saveCommand = new Command("Save", Command.OK, 0);
	static Command backCommand = new Command("Back", Command.BACK, 0);
  CommandListener dateTimeListener = new CommandListener()
  {
    
      @Override
    public void commandAction(Command c, Displayable d)
    {
      if (c == backCommand) {
        getOwner().currentDisplay.setCurrent(owner);
      } else if (c == saveCommand) {
			Calendar from = Calendar.getInstance();
			Calendar to = Calendar.getInstance();
			to.setTime(new Date(0L));
			
			if (d == dateCanvas) {
				from.setTime(dateCanvas.getTime());
	            to.set(Calendar.DAY_OF_MONTH, from.get(Calendar.DAY_OF_MONTH));
	            to.set(Calendar.MONTH, from.get(Calendar.MONTH));
	            to.set(Calendar.YEAR, from.get(Calendar.YEAR));
				date = to.getTime();
			} else {
				from.setTime(timeCanvas.getTime());
				to.set(Calendar.HOUR_OF_DAY, from.get(Calendar.HOUR_OF_DAY));
	            to.set(Calendar.MINUTE, from.get(Calendar.MINUTE));
				time = to.getTime();
			}


            updateDateTimeString();
			getOwner().currentDisplay.setCurrent(owner);
      }
    }
  };


  public DateField(String label, int mode)
  {
    this(label, mode, null);
  }


  	public DateField(String label, int mode, TimeZone timeZone) {
		super(label);
		super.setUI(DeviceFactory.getDevice().getUIFactory().createDateFieldUI(this));

		this.label = label;
		// TODO this is ignoring TimeZone!!
		this.setInputMode(mode);

		this.dateCanvas = new DateCanvas();
		this.dateCanvas.addCommand(saveCommand);
		this.dateCanvas.addCommand(backCommand);
		this.dateCanvas.setCommandListener(dateTimeListener);

		this.timeCanvas = new TimeCanvas();
		this.timeCanvas.addCommand(saveCommand);
		this.timeCanvas.addCommand(backCommand);
		this.timeCanvas.setCommandListener(dateTimeListener);
	}


  	public Date getDate() {
		if (ui.getClass().getName().equals("org.microemu.android.device.ui.AndroidDateFieldUI")) {
			return ((DateFieldUI) ui).getDate();
		} else {
			return this.date;
		}
	}

  	
	public void setDate(Date date) {
		if (ui.getClass().getName().equals("org.microemu.android.device.ui.AndroidDateFieldUI")) {
			((DateFieldUI) ui).setDate(date);
		} else {
			this.date = date;
			// TODO change the Canvas!!
			this.updateDateTimeString();
		}
	}


  public int getInputMode()
  {
    return this.mode;
  }


  	public void setInputMode(int mode) {
		if (mode < 1 || mode > 3) {
			throw new IllegalArgumentException();
		}

		this.mode = mode;
		
		if (ui.getClass().getName().equals("org.microemu.android.device.ui.AndroidDateFieldUI")) {
			((DateFieldUI) ui).setInputMode(mode);
		} else {
			this.dateTime = new ChoiceGroup(this.label, Choice.IMPLICIT, false);
			if ((mode & DateField.DATE) != 0) {
				this.dateTime.append("[date]", null);
			}
			if ((mode & DateField.TIME) != 0) {
				this.dateTime.append("[time]", null);
			}
		}
	}

//TWB - made public
        @Override
	public boolean isFocusable()
	{
		return true;
	}

    //TWB - made public
        @Override
	public int getHeight() {
		if (ui.getClass().getName().equals("org.microemu.android.device.ui.AndroidDateFieldUI")) {
			return super.getHeight();
		} else {
			return super.getHeight() + this.dateTime.getHeight();
		}
	}

//TWB - made public
  public int paint(Graphics g)
  {
    super.paintContent(g);
    
    g.translate(0, super.getHeight());
		this.dateTime.paint(g);
		g.translate(0, -super.getHeight());

    
    return this.getHeight();
  }

  //TWB - made public
  @Override
	public void setFocus(boolean state) {
		super.setFocus(state);

		if (ui.getClass().getName().equals("org.microemu.android.device.ui.AndroidDateFieldUI")) {
		} else {
			this.dateTime.setFocus(state);
		}
	}

  //TWB - made public
        @Override
  public boolean select()
  {
    this.dateTime.select();

    if (this.dateTime.getSelectedIndex() == 0 && (this.mode & DateField.DATE) != 0) {
      if (this.date != null) {
          this.dateCanvas.setTime(this.date);
      } else {
          this.dateCanvas.setTime(new Date());
      }
      getOwner().currentDisplay.setCurrent(this.dateCanvas);
    } else {
      if (this.time != null) {
          this.timeCanvas.setTime(this.time);
      } else {
    	  Calendar cal = Calendar.getInstance();
    	  cal.set(Calendar.YEAR, 1970);
    	  cal.set(Calendar.MONTH, Calendar.JANUARY);
    	  cal.set(Calendar.DAY_OF_MONTH, 1);
    	  cal.set(Calendar.HOUR_OF_DAY, 12);
    	  cal.set(Calendar.MINUTE, 0);
    	  cal.set(Calendar.SECOND, 0);
          this.timeCanvas.setTime(cal.getTime());
      }
      getOwner().currentDisplay.setCurrent(this.timeCanvas);
    }
      
    return true;
  }
  
  //TWB - made public
  @Override
  public int traverse(int gameKeyCode, int top, int bottom, boolean action)
	{
		return this.dateTime.traverse(gameKeyCode, top, bottom, action);
	}
  
  private String formatDate() {
	  if (this.date == null)
		  return "[date]";
	  Calendar cal = Calendar.getInstance();
	  cal.setTime(this.date);
	  
	  int day =  cal.get(Calendar.DAY_OF_MONTH);
	  int month =  cal.get(Calendar.MONTH) + 1;
	  int year =  cal.get(Calendar.YEAR);
	  
	  return Integer.toString(day) + "-" + month + "-" + year;
  }

  private String formatTime() {
	  if (this.time == null)
		  return "[time]";
	  Calendar cal = Calendar.getInstance();
	  cal.setTime(this.time);
	  
	  int hours =  cal.get(Calendar.HOUR_OF_DAY);
	  int minutes =  cal.get(Calendar.MINUTE);
	  
	  return Integer.toString(hours) + ":" + (minutes < 10? "0" : "") + minutes;
  }

  void updateDateTimeString()
  {
    if ((this.mode & DateField.DATE) != 0) {
      this.dateTime.set(0, formatDate(), null);
    }
    if ((this.mode & DateField.TIME) != 0) {
        this.dateTime.set((((this.mode & DATE) != 0)? 1 : 0), formatTime(), null);
    }
  } 
  
}

class DateCanvas extends Canvas {
	private final Object lockObject = new Object();

	Calendar cal;

    private int month, day, year;
    private int selected;
	
	public DateCanvas() {
		cal = Calendar.getInstance();
	}

	public Date getTime() {
		this.cal.set(Calendar.YEAR, year);
		this.cal.set(Calendar.MONTH, month);
		this.cal.set(Calendar.DAY_OF_MONTH, day);
		return this.cal.getTime();
	}

	public void setTime(Date time) {
		this.cal.setTime(time);
		year = cal.get(Calendar.YEAR);
		month = cal.get(Calendar.MONTH);
		day = cal.get(Calendar.DAY_OF_MONTH);
		repaint();
	}

        @Override
	public void paint(Graphics g) {
        int w = this.getWidth();
        int h = this.getHeight();

        g.setColor(0xffffff);
        g.fillRect(0, 0, w, h);
        
        Font font = Font.getFont(Font.FACE_MONOSPACE, Font.STYLE_BOLD, 
                Font.SIZE_MEDIUM);

        String dayStr = Integer.toString(day);
        if (day < 10)
            dayStr = "0" + dayStr;
        String monthStr = Integer.toString(month+1);
        if (month+1 < 10)
            monthStr = "0" + monthStr;
        String yearStr = Integer.toString(year);
        String delimiterStr = CommonSeps.getInstance().FORWARD_SLASH;
        
        int y = (h - font.getHeight()) >>> 1;

        int dayW = font.stringWidth(dayStr);
        int monthW = font.stringWidth(monthStr);
        int yearW = font.stringWidth(yearStr);
        int delimiterW = font.stringWidth(delimiterStr);

        int stringWidth = dayW + monthW + yearW + (delimiterW << 1);
        int offset = (w - stringWidth) >>> 1;
        int dOff = offset;
        int del1Off = dOff + dayW;
        int mOff = del1Off + delimiterW;
        int del2Off = mOff + monthW;
        int yOff = del2Off + delimiterW;
        
        g.setColor(0);
        g.setFont(font);
        // draw the delimiter 
        g.drawString(delimiterStr, del1Off, y, Graphics.LEFT | Graphics.TOP);
        g.drawString(delimiterStr, del2Off, y, Graphics.LEFT | Graphics.TOP);
        
        // draw the rectangles 
        
        // colors  
        int colorR, colorT;

        if (this.selected == 0) {
            colorR = 0x000000;
            colorT = 0xffffff;
        } else {
            colorR = 0xffffff;
            colorT = 0x000000;
        }
        
        g.setColor(colorR);
        g.fillRect(dOff, y, dayW, font.getHeight());
        g.setColor(colorT);
        g.drawString(dayStr, dOff, y, Graphics.LEFT | Graphics.TOP);

        if (this.selected == 1) {
            colorR = 0x000000;
            colorT = 0xffffff;
        } else {
            colorR = 0xffffff;
            colorT = 0x000000;
        }

        g.setColor(colorR);
        g.fillRect(mOff, y, monthW, font.getHeight());
        g.setColor(colorT);
        g.drawString(monthStr, mOff, y, Graphics.LEFT | Graphics.TOP);

        if (this.selected == 2) {
            colorR = 0x000000;
            colorT = 0xffffff;
        } else {
            colorR = 0xffffff;
            colorT = 0x000000;
        }

        g.setColor(colorR);
        g.fillRect(yOff, y, yearW, font.getHeight());
        g.setColor(colorT);
        g.drawString(yearStr, yOff, y, Graphics.LEFT | Graphics.TOP);
	}

        @Override
	public void keyPressed(int keycode) {
        synchronized (this.lockObject) {
        int k = getGameAction(keycode);
        
        if (k == Canvas.LEFT && this.selected > 0) {
            this.selected--;
            repaint();
        } else if (k == Canvas.RIGHT && this.selected < 2) {
            this.selected++;
            repaint();
        } else if (k == Canvas.UP) {
            Calendar cal = Calendar.getInstance();

            switch (this.selected) {
                case 0:  // day
                	cal.set(Calendar.YEAR, year);
                	cal.set(Calendar.MONTH, month);
                	cal.set(Calendar.DAY_OF_MONTH, day);
                	cal.set(Calendar.HOUR_OF_DAY, 1);
                	
                	cal.setTime(cal.getTime());
                	cal.add(Calendar.DAY_OF_MONTH, 1);
                	if(cal.get(Calendar.MONTH) == this.month)
                		this.day++;
                	else 
                		this.day = 1;
                	break;
                case 1: // month
                	if (this.month == Calendar.DECEMBER)
                		this.month = Calendar.JANUARY;
                	else 
                		this.month++;

                	cal.set(Calendar.YEAR, year);
                	cal.set(Calendar.MONTH, month);
                	cal.set(Calendar.DAY_OF_MONTH, 28);
                	cal.set(Calendar.HOUR_OF_DAY, 1);
                	
                	cal.setTime(cal.getTime());
                	cal.add(Calendar.DAY_OF_MONTH, 4);
                	int daysInMonth = 28+(4-cal.get(Calendar.DAY_OF_MONTH));
                	
                	if (this.day > daysInMonth)
                		this.day = daysInMonth;
                	break;
                case 2: // year
                	// arbitrary limit
                	if (this.year < 5000) {
                		this.year++;
                		
                		// here i simply use the fact that there
                		// were nor will be two lenient years in
                		// a row
	                	if (this.day == 29 && this.month == Calendar.FEBRUARY)
	                		this.day = 28;
                	}
                	break;
            }
            repaint();
        } else if (k == Canvas.DOWN) {
            Calendar cal = Calendar.getInstance();

            switch (this.selected) {
                case 0:  // day
                	if(this.day > 1)
                		this.day--;
                	else {
                    	cal.set(Calendar.YEAR, year);
                    	cal.set(Calendar.MONTH, month);
                    	cal.set(Calendar.DAY_OF_MONTH, 28);
                    	cal.set(Calendar.HOUR_OF_DAY, 1);
                    	
                    	cal.setTime(cal.getTime());
                    	cal.add(Calendar.DAY_OF_MONTH, 4);
                    	int daysInMonth = 28+(4-cal.get(Calendar.DAY_OF_MONTH));
                    	this.day = daysInMonth;
                	}
                	break;
                case 1: // month
                	if (this.month == Calendar.JANUARY)
                		this.month = Calendar.DECEMBER;
                	else 
                		this.month--;

                	cal.set(Calendar.YEAR, year);
                	cal.set(Calendar.MONTH, month);
                	cal.set(Calendar.DAY_OF_MONTH, 28);
                	cal.set(Calendar.HOUR_OF_DAY, 1);
                	
                	cal.setTime(cal.getTime());
                	cal.add(Calendar.DAY_OF_MONTH, 1);
                	int daysInMonth = 28+(4-cal.get(Calendar.DAY_OF_MONTH));
                	
                	if (this.day > daysInMonth)
                		this.day = daysInMonth;
                	break;
                case 2: // year
                	// arbitrary limit
                	if (this.year > 1000) {
                		this.year--;
                		// here i simply use the fact that there
                		// were nor will be two lenient years in
                		// a row
	                	if (this.day == 29 && this.month == Calendar.FEBRUARY)
	                		this.day = 28;
                	}
                	break;
            }
            repaint();
        }
        }
    }
}

class TimeCanvas extends Canvas {
	private final Object lockObject = new Object();

	Calendar cal;
	private int minutes, hours;
	private int selected;
	
	public TimeCanvas() {
		cal = Calendar.getInstance();
	}

	public Date getTime() {
		this.cal.set(Calendar.HOUR_OF_DAY, hours);
		this.cal.set(Calendar.MINUTE, minutes);
		return this.cal.getTime();
	}

	public void setTime(Date time) {
		this.cal.setTime(time);
		this.hours = this.cal.get(Calendar.HOUR_OF_DAY);
		this.minutes = this.cal.get(Calendar.MINUTE);
		repaint();
	}

        @Override
    public void paint(Graphics g) {
        int w = this.getWidth();
        int h = this.getHeight();

        g.setColor(0xffffff);
        g.fillRect(0, 0, w, h);
        
        Font font = Font.getFont(Font.FACE_MONOSPACE, Font.STYLE_BOLD, 
                Font.SIZE_MEDIUM);

        String hoursStr = Integer.toString(hours);
        if (hours < 10)
            hoursStr = "0" + hoursStr;
        String minutesStr = Integer.toString(minutes);
        if (minutes < 10)
            minutesStr = "0" + minutesStr;
        String delimiterStr = " : ";
        
        int y = (h - font.getHeight()) >>> 1;

        int hoursW = font.stringWidth(hoursStr);
        int minutesW = font.stringWidth(minutesStr);
        int delimiterW = font.stringWidth(delimiterStr);

        int stringWidth = hoursW + minutesW + delimiterW;
        int offset = (w - stringWidth) >>> 1;
        int hOff = offset;
        int dOff = offset + hoursW;
        int mOff = dOff + delimiterW;
        
        g.setColor(0);
        g.setFont(font);
        // draw the delimiter 
        g.drawString(delimiterStr, dOff, y, Graphics.LEFT | Graphics.TOP);
        
        // draw the rectangles 
        
        // colors  
        int colorR, colorT;

        if (this.selected == 0) {
            colorR = 0x000000;
            colorT = 0xffffff;
        } else {
            colorR = 0xffffff;
            colorT = 0x000000;
        }
        
        g.setColor(colorR);
        g.fillRect(hOff, y, hoursW, font.getHeight());
        g.setColor(colorT);
        g.drawString(hoursStr, hOff, y, Graphics.LEFT | Graphics.TOP);

        if (this.selected == 1) {
            colorR = 0x000000;
            colorT = 0xffffff;
        } else {
            colorR = 0xffffff;
            colorT = 0x000000;
        }

        g.setColor(colorR);
        g.fillRect(mOff, y, minutesW, font.getHeight());
        g.setColor(colorT);
        g.drawString(minutesStr, mOff, y, Graphics.LEFT | Graphics.TOP);
    }

    @Override
    public void keyPressed(int keycode) {
        synchronized (this.lockObject) {
        int k = getGameAction(keycode);
        
        if (k == Canvas.LEFT && this.selected > 0) {
            this.selected--;
            repaint();
        } else if (k == Canvas.RIGHT && this.selected < 1) {
            this.selected++;
            repaint();
        } else if (k == Canvas.UP) {
            switch (this.selected) {
                case 0:  // hours
                    this.hours++;
                    if (this.hours > 23)
                        this.hours = 0;
                    break;
                case 1: // minutes
                    this.minutes++;
                    if (this.minutes > 59)
                        this.minutes = 0;
                    break;
            }
            repaint();
        } else if (k == Canvas.DOWN) {
            switch (this.selected) {
                case 0:  // hours
                    this.hours--;
                    if (this.hours < 0)
                        this.hours = 23;
                    break;
                case 1: // minutes
                    this.minutes--;
                    if (this.minutes < 0)
                        this.minutes = 59;
                    break;
            }
            repaint();
        }
        }
    }
}