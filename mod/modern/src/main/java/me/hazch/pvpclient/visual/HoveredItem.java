package me.hazch.pvpclient.visual;

/**
 * The item under the mouse, told apart by its place and its name. Holds no game object, so keeping the last one
 * keeps nothing of a closed screen alive. The rest of the lore is left out: servers change it while it is shown.
 */
public record HoveredItem(int menu, int slot, String name) {
}
