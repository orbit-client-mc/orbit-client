package me.hazch.pvpclient.security.guard;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

import org.junit.jupiter.api.Test;

class TextBudgetTest {

	/** Minimal stand-in for a chat component: flattened iteration like vanilla's Text plus an optional hover. */
	private static final class Node {
		final List<Node> children = new ArrayList<>();
		Node hover;

		Iterator<Node> flatten() {
			List<Node> out = new ArrayList<>();
			collect(this, out);
			return out.iterator();
		}

		private static void collect(Node node, List<Node> out) {
			out.add(node);
			node.children.forEach(child -> collect(child, out));
		}
	}

	/** Vanilla-style translation bomb: every level references the same argument {@code width} times. */
	private static Iterator<Node> bomb(int depth, int width) {
		return new Iterator<>() {
			private final int[] counters = new int[depth];
			private boolean done;

			@Override
			public boolean hasNext() {
				return !done;
			}

			@Override
			public Node next() {
				for (int i = depth - 1; i >= 0; i--) {
					if (++counters[i] < width) {
						return new Node();
					}
					counters[i] = 0;
				}
				done = true;
				return new Node();
			}
		};
	}

	@Test
	void ordinaryMessageIsWithinBudget() {
		Node root = new Node();
		for (int i = 0; i < 20; i++) {
			root.children.add(new Node());
		}

		assertThat(TextBudget.exceeds(root, Node::flatten, node -> node.hover, 100)).isFalse();
	}

	@Test
	void exponentialExpansionIsDetectedWithoutWalkingIt() {
		Node root = new Node();
		// 64^8 components if fully expanded; the budget must stop after `limit` nodes.
		assertThat(TextBudget.exceeds(root, node -> bomb(8, 64), node -> null, 4_096)).isTrue();
	}

	@Test
	void hoverTextCountsTowardsTheBudget() {
		Node hover = new Node();
		for (int i = 0; i < 50; i++) {
			hover.children.add(new Node());
		}
		Node root = new Node();
		root.hover = hover;

		assertThat(TextBudget.exceeds(root, Node::flatten, node -> node.hover, 40)).isTrue();
		assertThat(TextBudget.exceeds(root, Node::flatten, node -> node.hover, 60)).isFalse();
	}

	@Test
	void inheritedHoverIsCountedOnlyOnce() {
		Node hover = new Node();
		for (int i = 0; i < 30; i++) {
			hover.children.add(new Node());
		}
		Node root = new Node();
		for (int i = 0; i < 10; i++) {
			Node child = new Node();
			child.hover = hover; // children inherit the parent's hover event in vanilla styles
			root.children.add(child);
		}

		// 11 components + 31 hover components = 42; counting the hover per child would be 321.
		assertThat(TextBudget.exceeds(root, Node::flatten, node -> node.hover, 50)).isFalse();
	}

	@Test
	void emptyIteratorIsFine() {
		assertThat(TextBudget.exceeds(new Node(), node -> Collections.emptyIterator(), node -> null, 1)).isFalse();
	}
}
