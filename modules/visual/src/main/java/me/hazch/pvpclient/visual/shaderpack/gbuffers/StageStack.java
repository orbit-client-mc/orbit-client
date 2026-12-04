package me.hazch.pvpclient.visual.shaderpack.gbuffers;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The stages of a world pass that are being drawn right now, innermost last. The game draws a stage inside another (block entities
 * inside the entities, the sun inside the sky), and a stage is left by name: leaving one also ends every stage that was entered
 * after it and not left, so a switch that has no matching end (entities to block entities) cannot leave the stack out of step.
 *
 * <p>Not thread safe: the render thread only.
 *
 * @param <T> what is kept with each stage, such as the program that draws it
 */
public final class StageStack<T> {

	/** Far deeper than the game ever nests; a stack this deep means enters without exits. */
	static final int MAX_DEPTH = 32;

	/** A stage that was entered, and what goes with it. */
	public record Frame<T>(GeometryStage stage, T payload) {
	}

	private final List<Frame<T>> frames = new ArrayList<>();

	/** @throws IllegalStateException when the stack is {@link #MAX_DEPTH} deep, which only a leak of stages can cause */
	public void push(GeometryStage stage, T payload) {
		if (frames.size() >= MAX_DEPTH) {
			throw new IllegalStateException("More than " + MAX_DEPTH + " stages entered and not left");
		}
		frames.add(new Frame<>(stage, payload));
	}

	/**
	 * Leaves the innermost entered {@code stage} and every stage inside it.
	 *
	 * @return whether there was such a stage; when not, nothing changes
	 */
	public boolean exit(GeometryStage stage) {
		for (int index = frames.size() - 1; index >= 0; index--) {
			if (frames.get(index).stage() == stage) {
				frames.subList(index, frames.size()).clear();
				return true;
			}
		}
		return false;
	}

	/** The stage being drawn, if any. */
	public Optional<Frame<T>> top() {
		return frames.isEmpty() ? Optional.empty() : Optional.of(frames.get(frames.size() - 1));
	}

	public boolean isEmpty() {
		return frames.isEmpty();
	}

	public int size() {
		return frames.size();
	}

	public void clear() {
		frames.clear();
	}
}
