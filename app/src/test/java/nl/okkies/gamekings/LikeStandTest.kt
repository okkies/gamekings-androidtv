package nl.okkies.gamekings

import org.junit.Assert.*
import org.junit.Test

class LikeStandTest {
    @Test fun trageStatusZetEenLikeNietTerug() {
        val s = LikeStand()
        val oud = s.vraag()
        assertEquals(true, s.druk())
        s.klaar(true)
        assertFalse(s.status(oud, gekoppeld = true, aan = false))
        assertTrue(s.geliket)
    }

    @Test fun statusTijdensEenDrukTeltNiet() {
        val s = LikeStand()
        s.druk()
        val tijdens = s.vraag()
        s.klaar(true)
        assertFalse(s.status(tijdens, gekoppeld = true, aan = false))
        assertTrue(s.geliket)
    }

    @Test fun tweedeDrukWachtOpDeEerste() {
        val s = LikeStand()
        assertEquals(true, s.druk())
        assertNull(s.druk())
        s.klaar(true)
        assertEquals(false, s.druk())
    }

    @Test fun misluktLaatDeStandStaanEnGeeftDeKnopVrij() {
        val s = LikeStand()
        assertTrue(s.status(s.vraag(), gekoppeld = true, aan = true))
        assertEquals(false, s.druk())
        s.klaar(null)
        assertTrue(s.geliket)
        assertEquals(false, s.druk())
    }

    @Test fun zonderKoppelingNooitGeliket() {
        val s = LikeStand()
        assertTrue(s.status(s.vraag(), gekoppeld = false, aan = true))
        assertFalse(s.geliket)
        s.druk()
        s.klaar(false) // the index asked for a new sign-in
        assertFalse(s.geliket)
        assertTrue(s.status(s.vraag(), gekoppeld = true, aan = true))
        assertTrue(s.geliket)
    }
}
