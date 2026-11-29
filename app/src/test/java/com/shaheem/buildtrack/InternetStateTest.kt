package com.shaheem.buildtrack

import com.shaheem.buildtrack.data.sync.DefaultInternetState
import org.junit.Assert.*
import org.junit.Test

class InternetStateTest {
    @Test fun captiveWifiIsOfflineUntilValidated() {
        val state = DefaultInternetState<String>()
        state.available("wifi")
        state.capabilities("wifi", true, false); assertFalse(state.online)
        state.capabilities("wifi", true, true); assertTrue(state.online)
        state.capabilities("wifi", true, false); assertFalse(state.online)
    }
    @Test fun oldWifiCallbacksCannotInvalidateNewMobileRoute() {
        val state = DefaultInternetState<String>()
        state.available("wifi"); state.capabilities("wifi", true, true)
        state.available("mobile"); state.capabilities("mobile", true, true)
        state.lost("wifi"); state.capabilities("wifi", true, false)
        assertTrue(state.online)
        state.lost("mobile"); assertFalse(state.online)
    }
    @Test fun validatedNonInternetNetworkDoesNotCount() {
        val state = DefaultInternetState<String>()
        state.available("ims"); state.capabilities("ims", false, true)
        assertFalse(state.online)
    }
}
