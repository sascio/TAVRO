package com.tavro.core.matcher

import java.text.Normalizer

internal actual fun normalizeNfd(input: String): String =
    Normalizer.normalize(input, Normalizer.Form.NFD)
