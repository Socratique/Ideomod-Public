package com.ideomancer.ideomod.block.machine;

/**
 * Machine Counter -- one output pulse every N input pulses.
 *
 * Specialization item: Note Block. N (1-256, default 4) is set in the GUI with
 * -10 / -1 / +1 / +10 buttons, which also show the count so far.
 *
 * Built on the Pulser: the same input face, rising-edge detection, anti-feedback
 * and fixed-length output pulse (pulser.pulse_duration, 2 ticks). The only
 * difference is shouldFire(): each rising edge adds one to the count, and only
 * the Nth fires a pulse (the count then starts again at 0). The count and N travel
 * with the block when it is moved, so a flying machine can count its own steps.
 *
 * Use: "after 19 steps, turn" -- an Engine clock into a Counter set to 19, its
 * output into a Toggle that picks the drive.
 *
 * Written by Claude, directed and guided by The Ideomancer.
 */
public class MachineCounterBlock extends MachinePulserBlock {

    public MachineCounterBlock(Properties properties) {
        super(properties);
    }

    @Override
    public MachineType getMachineType() {
        return MachineType.COUNTER;
    }

    @Override
    protected boolean shouldFire(MachineFrameBlockEntity machineBE) {
        int count = machineBE.getCounterCount() + 1;
        if (count >= machineBE.getCounterTarget()) {
            machineBE.setCounterCount(0);
            return true;
        }
        machineBE.setCounterCount(count);
        return false;
    }
}
