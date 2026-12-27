package br.com.neoremote;
interface ExtraRemote extends AutoCloseable {
  void press(int key)throws Exception;
  boolean supports(int key);
  String label();
  default void close(){}
}
