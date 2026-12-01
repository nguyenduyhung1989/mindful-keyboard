// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.search

import helium314.keyboard.latin.search.core.VietnameseNormalizer
import kotlin.test.Test
import kotlin.test.assertEquals

class VietnameseNormalizerTest {
    @Test fun foldsAllVietnameseVowelsAndStrokeD() {
        assertEquals("dong nghiep", VietnameseNormalizer.normalize("Đồng nghiệp"))
        assertEquals("da lat suong mu", VietnameseNormalizer.normalize("Đà Lạt sương mù"))
        assertEquals("a a a e e o o o u u y d", VietnameseNormalizer.normalize("á ằ ấ ệ ề ở ồ ổ ự ứ ý đ"))
        assertEquals("nguyen van a", VietnameseNormalizer.normalize("  NGUYỄN   Văn   Á  "))
    }

    @Test fun handlesEmptyAndPunctuationTokenization() {
        assertEquals("", VietnameseNormalizer.normalize("   "))
        assertEquals(emptyList(), VietnameseNormalizer.tokenize("   "))
        assertEquals(
            listOf("hop", "dong", "lao", "dong", "2026", "pdf"),
            VietnameseNormalizer.tokenize("Hợp-đồng_lao động 2026.pdf"),
        )
    }
}
