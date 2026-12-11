package me.hazch.pvpclient.probe;

/** On an armor stand's draw state: whether only the part every entity has was prepared. */
public interface BareStandState {

	void pvpclient$markBare();

	boolean pvpclient$isBare();
}
