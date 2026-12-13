package com.transport.app.util

import java.io.File
import java.security.MessageDigest

/** SHA-256 файла: хранится вместе с фото-описью, чтобы нельзя было подменить снимок. */
fun File.sha256(): String {
    val md = MessageDigest.getInstance("SHA-256")
    inputStream().use { s ->
        val buf = ByteArray(8192)
        while (true) {
            val n = s.read(buf)
            if (n < 0) break
            md.update(buf, 0, n)
        }
    }
    return md.digest().joinToString("") { "%02x".format(it) }
}
