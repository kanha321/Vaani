package com.kanhaji.vaani

import com.kanhaji.vaani.design.SuiteApplication
import com.kanhaji.vaani.di.vaaniModules

class VaaniApp : SuiteApplication() {
    override val appModules = vaaniModules
}
