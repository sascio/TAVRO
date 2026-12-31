// CI round21: new jvm actual (shared has a jvm target, :core did not);
// mirrors the iOS println actual exactly. Unwired.
package com.tavro.core.platform

actual object TavroLog {
    actual fun d(tag: String, message: String) {
        println("D/$tag: $message")
    }

    actual fun w(tag: String, message: String) {
        println("W/$tag: $message")
    }

    actual fun e(tag: String, message: String, throwable: Throwable?) {
        println("E/$tag: $message")
        throwable?.printStackTrace()
    }
}
