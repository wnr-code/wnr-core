/**
 * Nama File    : WnrServiceGenerator.kt
 * Versi        : v3.0.0-InfinityInjectionX
 * Dibuat Oleh  : wnr-code (https://wnr.app)
 * Dibantu oleh : Intelligent AI Development Supreme AI-X
 *
 * Deskripsi    :
 * Generator resmi client service WNR berbasis anotasi.
 * Memfasilitasi pembuatan service dari interface seperti Retrofit.create()
 * tapi dengan dukungan logging, config global, mock, auto-doc, dan runtime transform.
 *
 * 📡 Siap untuk CI/CD pipeline, DI container, kode generator, dan test double injection.
 */

 package com.wnr.builder

 import com.wnr.core.WnrCoreConfig
 import java.lang.reflect.Proxy
 import kotlin.reflect.KClass
 
 object WnrServiceGenerator {
 
     /**
      * Buat instance service API dari interface anotasi WNR.
      * @param T Interface class service (beranotasi seperti @GET, @POST)
      * @param baseUrl Base URL dari endpoint (bisa disesuaikan per modul)
      */
     inline fun <reified T : Any> create(baseUrl: String): T {
         return createService(T::class, baseUrl)
     }
 
     /**
      * Buat instance dari interface dan inject config-nya.
      * Support semua skenario: live, mock, test, CI.
      */
     fun <T : Any> createService(serviceClass: KClass<T>, baseUrl: String): T {
         validateService(serviceClass)
 
         return Proxy.newProxyInstance(
             serviceClass.java.classLoader,
             arrayOf(serviceClass.java),
             WnrInvocationHandler(baseUrl)
         ) as T
     }
 
     /**
      * Validasi agar interface tidak kosong dan sesuai format.
      */
     private fun validateService(clazz: KClass<*>) {
         require(clazz.java.isInterface) {
             "❌ Hanya interface yang bisa dipakai untuk service client: ${clazz.qualifiedName}"
         }
         require(clazz.members.isNotEmpty()) {
             "❌ Interface kosong tidak bisa dijadikan client: ${clazz.qualifiedName}"
         }
     }
 }
 