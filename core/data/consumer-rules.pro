# Consumer rules for :core:data
# usb-serial-for-android uses reflection inside UsbSerialProber ProbeTable
-keep class com.hoho.android.usbserial.driver.** { *; }
-dontwarn com.hoho.android.usbserial.**
