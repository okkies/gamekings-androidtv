package nl.okkies.gamekings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReclameTest {
    @Test fun advertentiesGaanNietDeDeurUit() {
        for (u in listOf("https://securepubads.g.doubleclick.net/tag/js/gpt.js", "https://www.googletagservices.com/tag/js/gpt.js",
                "https://pagead2.googlesyndication.com/pagead/gen_204?id=1", "https://stats.g.doubleclick.net/j/collect?v=1",
                "https://adservice.google.nl/adsid/integrator.js", "https://www.google.com/pagead/1p-user-list/1/",
                "https://tempest.services.disqus.com/ads-iframe/taboola/?category=x", "https://cdn.taboola.com/libtrc/loader.js",
                "https://ib.adnxs.com/getuid?x", "https://gum.criteo.com/sync?c=72", "https://ep1.adtrafficquality.google/getconfig/sodar?x=a|b"))
            assertEquals(u, "", Reclame.vervanging(u))
    }

    @Test fun hunLaderLaatEenLegeWachtrijAchter() = assertEquals(Reclame.LEGE_WACHTRIJ,
        Reclame.vervanging("https://www.gamekings.tv/wp-content/themes/gamekings2016/js/google/dfp-init.js?x86884"))

    @Test fun paginaEnStatistiekLadenGewoon() {
        for (u in listOf("https://www.gamekings.tv/nieuws/een-artikel/", "https://www.google-analytics.com/analytics.js",
                "https://www.google-analytics.com/j/collect?v=1&dl=https%3A%2F%2Fdoubleclick.net", "https://region1.google-analytics.com/g/collect?v=2",
                "https://www.googletagmanager.com/gtag/js?id=G-1", "https://notdoubleclick.net/x.js",
                "https://www.gamekings.tv/wp-content/themes/gamekings2016/js/scripts.js?v=7", "https://gamekings.disqus.com/count.js", "https://disqus.com/embed/comments/?base=default"))
            assertNull(u, Reclame.vervanging(u))
    }
}
