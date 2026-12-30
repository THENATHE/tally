package com.thenathe.tally.planning;

import com.thenathe.tally.rules.Specificity;

/**
 * One chest as a place for one kind of item.
 *
 * @param signed    whether it is a sign or a ledger that lets the item in
 * @param match     how specifically they ask for the item, or null if they don't
 * @param holdsItem whether the chest already has the item, or a golem is on its way there with it
 * @param empty     whether the chest is empty and no golem is bringing anything else
 * @param room      how many of the item still fit
 * @param distance  squared distance from where the golem sets out
 */
public record DestinationOption<S>(S storage, boolean signed, Specificity match, boolean holdsItem, boolean empty, int room, double distance) {
}
