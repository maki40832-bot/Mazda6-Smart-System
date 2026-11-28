# Safety design / تصميم الأمان

## Mandatory restrictions
The app must never control: brakes, vehicle speed, throttle, door locks, steering, airbags, immobilizer — and never updates firmware.

## How it is enforced (code, not promises)

1. **`core/safety/CommandPolicy`** — the only path to the OBD adapter. Whitelist:
   - Adapter link setup: `ATZ ATE0/1 ATL0/1 ATS0/1 ATH0/1 ATSP0 ATAT0-2 ATSTxx`, read-only info `ATRV ATDP ATDPN ATI AT@1`
   - OBD reads: Mode `01xx` (live data), `03` (stored DTC), `07` (pending DTC), `0A` (permanent DTC), `09xx` (VIN / vehicle info)
   - **Everything else is rejected before it reaches the car**: Mode `04` (clear codes), `08` (on-board control),
     all UDS services (`10 11 14 27 2E 2F 31 34–37 3B`…), `ATSH`/`ATCRA` (addressing modules), `ATMA`, `ATPP`, `ATWM`, `ATBD`…
   - Unit tests: `SafetyTests` verify blocked commands throw and never reach the transport.
2. **No raw write API exists** in the app. `ElmSession.query()` always calls `CommandPolicy.requireAllowed()`.
3. **Comfort (climate) control** goes only through `SafeComfortController`:
   - `ComfortFunction` contains only A/C, fan, temperature set-point, recirculation, rear defrost — no safety system exists in the type.
   - Unlocked only if: backend has published documentation **and** declares this vehicle compatible (VIN) **and** a read-only self-test passed this session **and** the user opted in; values are range-checked and rate-limited (≥ 500 ms).
   - **No backend ships today**: the 2009 Mazda 6 climate panel isn't reachable via standard OBD-II and the head unit's CAN decoder (MCU TS7.4.6) has no public protocol, so control is disabled and the screen shows readings only.
4. Real data only: PIDs are polled only if the ECU reports them as supported (`0100/0120/0140/0160`). Missing values are shown as "—" / "Not supported", never simulated.
