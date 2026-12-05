# Initial device tiers

S starts at 12 GiB total RAM, A at 8 GiB, B at 6 GiB, and C below 6 GiB. An Android low-RAM device initially uses C. These tiers are provisional. Saving a device benchmark tier overrides the initial tier. Available RAM, thermal state, power mode and storage remain separate observations and the live RAM and storage checks apply regardless of tier. A GPU or NPU reported by the system marks a candidate for a runtime probe. A successful model load establishes backend availability.
