package com.burk.local;
final class NativeEngine {
  static { System.loadLibrary("burkengine"); }
  interface Listener { void onBytes(byte[] bytes); }
  static native long open(String path);
  static native int generate(long model, byte[] prompt, int maxTokens, Listener listener);
  static native int vision(String weights,String projector,byte[] question,String[] files,Listener listener);
  static native void resetCancel();
  static native void cancel();
  static native void close(long model);
}
