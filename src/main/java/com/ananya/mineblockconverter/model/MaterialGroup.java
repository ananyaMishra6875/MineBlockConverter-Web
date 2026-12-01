package com.ananya.mineblockconverter.model;

import java.util.List;

/** One family in the dropdown, e.g. "Wood" with Logs, Planks, Stairs, ... */
public record MaterialGroup(String family, List<String> items) {
}
