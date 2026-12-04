package jr.brian.jarnfe.library

import org.junit.After
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class JarnCompanionSlotTest {
    private val stacks = JarnLayoutCompanion("stacks") {}
    private val lanes = JarnLayoutCompanion("lanes") {}

    @After
    fun clear() {
        JarnCompanionSlot.withdraw(stacks)
        JarnCompanionSlot.withdraw(lanes)
    }

    @Test
    fun `nothing is offered until a layout offers its companion`() {
        assertNull(JarnCompanionSlot.current)
        JarnCompanionSlot.offer(stacks)
        assertSame(stacks, JarnCompanionSlot.current)
        JarnCompanionSlot.withdraw(stacks)
        assertNull(JarnCompanionSlot.current)
    }

    @Test
    fun `the newest offer wins and withdrawing it falls back to the one before`() {
        JarnCompanionSlot.offer(stacks)
        JarnCompanionSlot.offer(lanes)
        assertSame(lanes, JarnCompanionSlot.current)
        JarnCompanionSlot.withdraw(lanes)
        assertSame(stacks, JarnCompanionSlot.current)
    }

    @Test
    fun `an old layout leaving never removes the new one`() {
        JarnCompanionSlot.offer(stacks)
        JarnCompanionSlot.offer(lanes)
        JarnCompanionSlot.withdraw(stacks)
        assertSame(lanes, JarnCompanionSlot.current)
    }

    @Test
    fun `Now keeps its own content while the setting is off or no companion is offered`() {
        assertNull(jarnShownCompanion(settingOn = false, offered = stacks))
        assertNull(jarnShownCompanion(settingOn = true, offered = null))
        assertSame(stacks, jarnShownCompanion(settingOn = true, offered = stacks))
    }
}
