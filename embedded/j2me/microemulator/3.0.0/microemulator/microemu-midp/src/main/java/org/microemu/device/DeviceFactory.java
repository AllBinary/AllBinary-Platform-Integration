/*
 *  MicroEmulator
 *  Copyright (C) 2002 Bartek Teodorczyk <barteo@barteo.net>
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
 
package org.microemu.device;


public class DeviceFactory 
{
  private static Device device;

  private static FontManager fontManager;
  
  
  public static Device getDevice()
  {
    return DeviceFactory.device;
  }
  
  
  /** The font manager of the device unless another one was set. */
  public static FontManager getFontManager()
  {
    if (DeviceFactory.fontManager != null) {
      return DeviceFactory.fontManager;
    }
    return DeviceFactory.device.getFontManager();
  }


  /** For a renderer with its own fonts. Text is then measured with the same font that draws it. */
  public static void setFontManager(FontManager fontManager)
  {
    DeviceFactory.fontManager = fontManager;
  }


  public static void setDevice(Device device)
  {
	  if (DeviceFactory.device != null) {
		  DeviceFactory.device.destroy();
	  }
	  device.init();
	  DeviceFactory.device = device;
  }
  
}
