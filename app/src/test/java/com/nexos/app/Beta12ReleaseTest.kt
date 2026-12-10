package com.nexos.app

import org.junit.Assert.assertEquals
import org.junit.Test

class Beta12ReleaseTest {
    @Test fun betaElevenSortsBeforeBetaTwelve() {
        assertEquals(-1, ReleaseVersionComparator.compare("2.0.0-beta.11", "2.0.0-beta.12"))
    }

    @Test fun stableSortsAfterSameVersionPrerelease() {
        assertEquals(-1, ReleaseVersionComparator.compare("2.0.0-beta.12", "2.0.0"))
        assertEquals(1, ReleaseVersionComparator.compare("2.0.0", "2.0.0-beta.12"))
        assertEquals(-1, ReleaseVersionComparator.compare("2.0.0", "2.0.1-beta.1"))
    }

    @Test fun prereleaseNumericIdentifiersCompareNumerically() {
        assertEquals(-1, ReleaseVersionComparator.compare("2.0.0-beta.9", "2.0.0-beta.10"))
    }

    @Test fun releaseCandidateSortsAfterBetaByIdentifier() {
        assertEquals(-1, ReleaseVersionComparator.compare("2.0.0-beta.12", "2.0.0-rc.1"))
    }

    @Test fun equalVersionsCompareAsEqual() {
        assertEquals(0, ReleaseVersionComparator.compare("v2.0.0-beta.12", "2.0.0-beta.12"))
    }
}
