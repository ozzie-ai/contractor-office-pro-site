"""Deterministic electrical checks (code computes; the AI only extracts). Currently: voltage drop on long runs.

Voltage drop, single-phase: VD = 2 · K · I · L / CM, with K = 12.9 Ω·cmil/ft (copper) or 21.2 (aluminum),
I = load current (A), L = one-way length (ft), CM = conductor area in circular mils. Target ≤ 3 % on a branch circuit
(NEC informational note 210.19(A)); we flag anything above it and suggest the smallest copper size that meets it."""
from __future__ import annotations

import re

CIRCULAR_MILS = {"14": 4110, "12": 6530, "10": 10380, "8": 16510, "6": 26240, "4": 41740, "3": 52620, "2": 66360,
                 "1": 83690, "1/0": 105600, "2/0": 133100, "3/0": 167800, "4/0": 211600, "250": 250000, "300": 300000,
                 "350": 350000, "400": 400000, "500": 500000}
K_COPPER = 12.9
MAX_DROP_PCT = 3.0


def voltage_drop_pct(size: str, amps: float, feet: float, volts: float = 240) -> float:
    return 2 * K_COPPER * amps * feet / CIRCULAR_MILS[size] / volts * 100


def smallest_size_within(amps: float, feet: float, volts: float = 240, max_pct: float = MAX_DROP_PCT) -> str | None:
    for size in CIRCULAR_MILS:
        if voltage_drop_pct(size, amps, feet, volts) <= max_pct:
            return size
    return None


def label(size: str) -> str:
    return f"#{size}" if size in {"14", "12", "10", "8", "6", "4", "3", "2", "1"} or "/" in size else f"{size} kcmil"


_SIZE = re.compile(r"(?:#\s*(\d{1,2}(?:/0)?)|(\d{1,2}(?:/0)?)\s*(?:awg|ga\b|gauge))", re.I)
_LOAD_AMPS = re.compile(r"(\d{2,3})\s*(?:a|amps?|amperios?)\b(?=[^.]{0,40}(?:charger|cargador|heater|calentador))"
                        r"|(?:charger|cargador)[^.]{0,30}?(\d{2,3})\s*(?:a|amps?|amperios?)\b", re.I)


def find_conductor_size(text: str) -> str | None:
    for m in _SIZE.finditer(text):
        size = (m.group(1) or m.group(2)).lower()
        if size in CIRCULAR_MILS:
            return size
    return None


def find_load_amps(text: str) -> float | None:
    m = _LOAD_AMPS.search(text)
    return float(m.group(1) or m.group(2)) if m else None


def voltage_drop_warning(notes: str, run_feet: float | None, language: str | None) -> tuple[str, list[str]] | None:
    """A plain-words question (with tap choices) when the stated wire is too small for the run, else None."""
    if not run_feet or run_feet < 100:
        return None
    amps, size = find_load_amps(notes), find_conductor_size(notes)
    if not amps or not size:
        return None
    drop = voltage_drop_pct(size, amps, run_feet)
    if drop <= MAX_DROP_PCT:
        return None
    better = smallest_size_within(amps, run_feet)
    feet = f"{run_feet:,.0f}"
    if language == "es":
        q = (f"A {feet} pies con {amps:.0f} A, el cable {label(size)} pierde ~{drop:.0f}% de voltaje (meta: 3%). "
             f"¿Usar {label(better)} de cobre?" if better else f"A {feet} pies, el cable {label(size)} pierde ~{drop:.0f}% de voltaje. ¿Cómo lo resolvemos?")
        choices = [f"Sí, {label(better)} cobre" if better else "Subpanel cerca", "Usar aluminio", f"Dejar {label(size)}"]
    else:
        q = (f"At {feet} ft and {amps:.0f} A, {label(size)} wire drops ~{drop:.0f}% voltage (target 3%). "
             f"Use {label(better)} copper?" if better else f"At {feet} ft, {label(size)} wire drops ~{drop:.0f}% voltage. How should we handle it?")
        choices = [f"Yes, {label(better)} copper" if better else "Subpanel near charger", "Use aluminum", f"Keep {label(size)}"]
    return q, choices
