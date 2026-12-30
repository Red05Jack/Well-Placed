package dev.wellplaced.rules;

import java.util.EnumSet;
import java.util.Set;

/** The rules that currently apply. Immutable, because it is read from several threads. */
public record RuleSet(Set<Feature> enabled, BlockFilter blocked) {
	public static final RuleSet DEFAULT = new RuleSet(EnumSet.allOf(Feature.class), BlockFilter.EMPTY);
	/** Used for servers without this mod. */
	public static final RuleSet NOTHING = new RuleSet(EnumSet.noneOf(Feature.class), BlockFilter.EMPTY);

	public RuleSet {
		enabled = Set.copyOf(enabled);
	}

	/** Whether the function can be used. */
	public boolean IsEnabled(Feature feature) {
		return this.enabled.contains(feature);
	}

	/** Returns a copy with the function switched on or off. */
	public RuleSet With(Feature feature, boolean isEnabled) {
		Set<Feature> changed = EnumSet.noneOf(Feature.class);
		changed.addAll(this.enabled);
		if (isEnabled) {
			changed.add(feature);
		} else {
			changed.remove(feature);
		}

		return new RuleSet(changed, this.blocked);
	}
}
