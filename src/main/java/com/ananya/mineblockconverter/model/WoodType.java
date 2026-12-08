package com.ananya.mineblockconverter.model;

import java.util.Map;

/**
 * A wood type and what each wood item is called in it, e.g. "Crimson" with
 * Logs → "Crimson Stems", Stairs → "Crimson Stairs". Items the wood doesn't have are left out.
 */
public record WoodType(String name, Map<String, String> items) {
}
