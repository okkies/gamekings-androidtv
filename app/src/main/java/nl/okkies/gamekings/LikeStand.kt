package nl.okkies.gamekings

/**
 * What the YouTube Like button shows, apart from the screen so it can be tested without a tv.
 * Main thread only. The index answers late and out of order: an answer only counts when nothing newer happened.
 */
class LikeStand {
    var geliket = false
        private set
    private var bezig = false
    private var nummer = 0

    /** Call before asking the index for the status; give the number back with the answer. */
    fun vraag(): Int = ++nummer

    /** Takes over a status answer. False when it is stale and the button stays as it is. */
    fun status(nr: Int, gekoppeld: Boolean, aan: Boolean): Boolean {
        if (nr != nummer) return false
        geliket = gekoppeld && aan
        return true
    }

    /** A press: the like to ask for, or null while the previous press is still under way. */
    fun druk(): Boolean? {
        if (bezig) return null
        bezig = true
        nummer++
        return !geliket
    }

    /** The press is answered. [nu] is the new state, null when it failed and nothing changed. */
    fun klaar(nu: Boolean?) {
        bezig = false
        nummer++ // a status question asked during the press may have been answered before it
        if (nu != null) geliket = nu
    }
}
