package com.mio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** GV1.0：远程 JRE 目录名兜底解析（jre8→1.8、jre17→17、jre25→25）。 */
class JavaManagerVersionNameTest {

    @Test fun jre8MapsTo18() = assertEquals("1.8", JavaManager.versionFromDirName("jre8"))

    @Test fun jre17MapsTo17() = assertEquals("17", JavaManager.versionFromDirName("jre17"))

    @Test fun jre21MapsTo21() = assertEquals("21", JavaManager.versionFromDirName("jre21"))

    @Test fun jre25MapsTo25() = assertEquals("25", JavaManager.versionFromDirName("jre25"))

    @Test fun uppercaseIsAccepted() = assertEquals("25", JavaManager.versionFromDirName("JRE25"))

    @Test fun dashIsAccepted() = assertEquals("17", JavaManager.versionFromDirName("jre-17"))

    @Test fun otherNamesReturnNull() = assertNull(JavaManager.versionFromDirName("custom-runtime"))

    @Test fun emptyNameReturnsNull() = assertNull(JavaManager.versionFromDirName(""))

    @Test fun bareNumberReturnsNull() = assertNull(JavaManager.versionFromDirName("25"))

    @Test fun jreWithoutNumberReturnsNull() = assertNull(JavaManager.versionFromDirName("jre"))
}