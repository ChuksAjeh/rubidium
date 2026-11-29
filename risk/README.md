# Risk

Planned. Pre-trade risk: `RiskLimits` (per-account limits from config), `RiskState` (open quantity, position and token bucket per account), one check per rule, and a `RiskEngine` that runs the checks in order and returns pass or a reject code. It knows nothing about FIX or threads.
