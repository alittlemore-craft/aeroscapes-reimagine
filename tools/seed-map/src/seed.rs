// Long.parseLong accepts decimal digits in the BMP. Overflow and non-numeric
// input fall back to String.hashCode on the original trimmed UTF-16 sequence.
pub fn parse(raw: &str) -> Option<i64> {
    const ZEROS: &[u32] = &[
        0x30, 0x660, 0x6f0, 0x7c0, 0x966, 0x9e6, 0xa66, 0xae6, 0xb66, 0xbe6, 0xc66, 0xce6, 0xd66,
        0xde6, 0xe50, 0xed0, 0xf20, 0x1040, 0x1090, 0x17e0, 0x1810, 0x1946, 0x19d0, 0x1a80, 0x1a90,
        0x1b50, 0x1bb0, 0x1c40, 0x1c50, 0xa620, 0xa8d0, 0xa900, 0xa9d0, 0xa9f0, 0xaa50, 0xabf0,
        0xff10,
    ];
    let s = raw.trim_matches(|c| c <= ' ');
    if s.is_empty() {
        return None;
    }
    let decimal: String = s
        .chars()
        .map(|c| {
            let n = c as u32;
            ZEROS
                .iter()
                .find_map(|&z| char::from_digit(n.wrapping_sub(z), 10))
                .unwrap_or(c)
        })
        .collect();
    Some(decimal.parse().unwrap_or_else(|_| {
        s.encode_utf16()
            .fold(0i32, |h, v| h.wrapping_mul(31).wrapping_add(v.into()))
            .into()
    }))
}
#[cfg(test)]
mod tests {
    use super::parse;
    #[test]
    fn parses_java_long_or_utf16_hash() {
        for (s, v) in [
            (" -9223372036854775808 ", i64::MIN),
            ("9223372036854775807", i64::MAX),
            ("9007199254740993", 9007199254740993),
            ("9223372036854775808", -1773151197),
            (" +４٢ ", 42),
            ("Аэропорт", 55709084),
            ("x🎮", 1888618),
        ] {
            assert_eq!(parse(s), Some(v));
        }
        assert_eq!(parse("    "), None);
    }
}
