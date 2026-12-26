package org.steadyschool.present

import android.app.Application
import org.junit.Test

class StartupTest {
    @Test fun defaultAndroidFactoryCanFindSchoolViewModelConstructor() {
        // AndroidViewModelFactory uses getConstructor(Application.class) with an exact type match.
        SchoolViewModel::class.java.getConstructor(Application::class.java)
    }
}
