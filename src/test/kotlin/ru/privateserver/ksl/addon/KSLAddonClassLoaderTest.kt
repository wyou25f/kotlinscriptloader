package ru.privateserver.ksl.addon
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test

class KSLAddonClassLoaderTest {

    @Test
    fun `loads addon classes after checking the parent first`() {
        val addonLoader = javaClass.classLoader
        val loader = KSLAddonClassLoader(ClassLoader.getPlatformClassLoader(), listOf(addonLoader))

        assertSame(javaClass, loader.loadClass(javaClass.name))
    }

    @Test
    fun `keeps parent classes authoritative`() {
        val loader = KSLAddonClassLoader(javaClass.classLoader, listOf(ClassLoader.getSystemClassLoader()))

        assertSame(String::class.java, loader.loadClass(String::class.java.name))
        assertNotNull(loader.getResource("java/lang/String.class"))
    }
    @Test
    fun `does not hide linkage failures from addon delegates`() {
        val linkageFailure = NoClassDefFoundError("missing dependency")
        val brokenAddonLoader = object : ClassLoader(null) {
            override fun loadClass(name: String): Class<*> {
                if (name == "example.addon.BrokenType") throw linkageFailure
                throw ClassNotFoundException(name)
            }
        }
        val loader = KSLAddonClassLoader(ClassLoader.getPlatformClassLoader(), listOf(brokenAddonLoader))

        val actual = assertThrows(NoClassDefFoundError::class.java) {
            loader.loadClass("example.addon.BrokenType")
        }
        assertSame(linkageFailure, actual)
    }

    @Test
    fun `continues to the next addon delegate when a class is absent`() {
        val missing = object : ClassLoader(null) {
            override fun loadClass(name: String): Class<*> = throw ClassNotFoundException(name)
        }
        val available = javaClass.classLoader
        val loader = KSLAddonClassLoader(ClassLoader.getPlatformClassLoader(), listOf(missing, available))

        assertSame(javaClass, loader.loadClass(javaClass.name))
    }

}
