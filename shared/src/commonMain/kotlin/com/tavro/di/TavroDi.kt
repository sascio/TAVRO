// TAVRO DI Step 2, Slice B — temporary migration bridge (LOCAL staging, sascio).
// Compile/device UNVERIFIED.
//
// DELETE AFTER REBIND: exists only so the 133 unconverted `getInstance` call
// sites (22 singletons / 48 UI files) can be mechanically rebound to
// `TavroDi.require().core.…` during UI combine without threading constructors
// through 259 files in one step. New code must take AppContainer (or the
// specific interface) by constructor and never touch this object.
package com.tavro.di

object TavroDi {
    private var container: AppContainer? = null

    /** Called once at startup by the platform entry point. */
    fun install(container: AppContainer) {
        check(this.container == null) { "TavroDi.install() called twice" }
        this.container = container
    }

    fun require(): AppContainer =
        checkNotNull(container) { "TavroDi not installed; platform entry point must install() first" }

    fun isInstalled(): Boolean = container != null

    /** Tests only: drop the installed container between cases. */
    fun resetForTest() {
        container?.clearSession()
        container = null
    }
}
