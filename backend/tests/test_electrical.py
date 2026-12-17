import pytest

from app.electrical import find_conductor_size, find_load_amps, smallest_size_within, voltage_drop_pct, voltage_drop_warning

from .conftest import SECRET_NOTE


def test_voltage_drop_math_matches_the_textbook():
    # 48 A, 1000 ft, #6 Cu, 240 V: 2 × 12.9 × 48 × 1000 / 26240 = 47.2 V → 19.7 %
    assert round(voltage_drop_pct("6", 48, 1000), 1) == 19.7
    assert round(voltage_drop_pct("3/0", 48, 1000), 1) == 3.1  # just over 3 %
    assert smallest_size_within(48, 1000) == "4/0"
    assert smallest_size_within(48, 50) == "10"  # voltage drop only; ampacity is never relaxed (only upsizes are suggested)


@pytest.mark.parametrize("text,size,amps", [
    ("Running wire and conduit 1000 ft to an EV charger. Charger will be 48A. EMT and #6 wire.", "6", 48),
    ("cargador de 40 amperios, cable 8 AWG", "8", 40),
    ("Panel is 200A, no load given, #6", "6", None),
])
def test_finds_wire_size_and_load_current(text, size, amps):
    assert find_conductor_size(text) == size
    assert find_load_amps(text) == amps


def test_warns_on_long_undersized_runs_only():
    notes = "1000 ft run to an EV charger, charger will be 48A, #6 wire"
    q, choices = voltage_drop_warning(notes, 1000, "en")
    assert "20%" in q and "#4/0" in q and choices[0] == "Yes, #4/0 copper"
    assert voltage_drop_warning(notes.replace("1000", "40"), 40, "en") is None
    es, _ = voltage_drop_warning(notes, 1000, "es")
    assert "pies" in es


def test_interpret_adds_the_voltage_drop_question_first(client, auth_headers, fakes):
    from app.schemas import WorkItem
    original = fakes["interpreter"].interpret

    async def with_run(request):
        result = await original(request)
        result.tasks.append(WorkItem(category="wire", task_code="ELEC.WIRE.RUN", description_en="Wire run", description_es="Cable",
                                     quantity=1000, unit="linear ft", specifications=["#6"], status="included_now", evidence="stated"))
        return result
    fakes["interpreter"].interpret = with_run
    body = {"description": f"1000 ft to the EV charger, charger will be 48A, #6 copper. {SECRET_NOTE}", "language": "en"}
    q = client.post("/v1/interpret", json=body, headers=auth_headers).json()["interpretation"]["questions"]
    assert q[0]["question"].startswith("At 1,000 ft and 48 A, #6 wire drops") and len(q) <= 4
