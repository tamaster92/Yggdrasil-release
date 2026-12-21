@file:Suppress("MaxLineLength", "MagicNumber", "ktlint:standard:max-line-length")

package dev.yggdrasil.core.data

import dev.yggdrasil.core.model.GameSystem

/** Systems for the home grid. Names, colours and icons come from the HomeC mockup; counts and hours are invented. */
internal object SystemSeeds {
    val all: List<GameSystem> =
        listOf(
            GameSystem(
                "ps2", "PlayStation 2", "Sony", 2000, 128, 412, 0xFF243066, 0xFF9FB0FF,
                "M25 10h14a3 3 0 0 1 3 3v38a3 3 0 0 1 -3 3h-14a3 3 0 0 1 -3 -3v-38a3 3 0 0 1 3 -3zM26 20l12 0M29 44a3 3 0 1 0 6 0a3 3 0 1 0 -6 0z",
            ),
            GameSystem(
                "switch", "Switch", "Nintendo", 2017, 52, 96, 0xFF662228, 0xFFFF9B9F,
                "M15 20h34a7 7 0 0 1 7 7v12a7 7 0 0 1 -7 7h-34a7 7 0 0 1 -7 -7v-12a7 7 0 0 1 7 -7zM21 25h22a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-22a2 2 0 0 1 -2 -2v-12a2 2 0 0 1 2 -2zM11.5 33a2 2 0 1 0 4 0a2 2 0 1 0 -4 0zM48.5 33a2 2 0 1 0 4 0a2 2 0 1 0 -4 0z",
            ),
            GameSystem(
                "3ds", "3DS", "Nintendo", 2011, 44, 120, 0xFF66223F, 0xFFFF9FC9,
                "M17 8h30a3 3 0 0 1 3 3v15a3 3 0 0 1 -3 3h-30a3 3 0 0 1 -3 -3v-15a3 3 0 0 1 3 -3zM17 35h30a3 3 0 0 1 3 3v15a3 3 0 0 1 -3 3h-30a3 3 0 0 1 -3 -3v-15a3 3 0 0 1 3 -3zM14 32l36 0",
            ),
            GameSystem(
                "psp", "PSP", "Sony", 2004, 58, 88, 0xFF17474F, 0xFF7FD8E4,
                "M12 21h40a7 7 0 0 1 7 7v10a7 7 0 0 1 -7 7h-40a7 7 0 0 1 -7 -7v-10a7 7 0 0 1 7 -7zM22 26h20a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2h-20a2 2 0 0 1 -2 -2v-10a2 2 0 0 1 2 -2zM12 30l0 6M9 33l6 0M48.5 33a2.5 2.5 0 1 0 5.0 0a2.5 2.5 0 1 0 -5.0 0z",
            ),
            GameSystem(
                "gamecube", "GameCube", "Nintendo", 2001, 36, 64, 0xFF3B2D6B, 0xFFBBA8FF,
                "M18 17h28a6 6 0 0 1 6 6v24a6 6 0 0 1 -6 6h-28a6 6 0 0 1 -6 -6v-24a6 6 0 0 1 6 -6zM25 17l0 -6M25 11l14 0M39 11l0 6M24 35a8 8 0 1 0 16 0a8 8 0 1 0 -16 0z",
            ),
            GameSystem(
                "dreamcast", "Dreamcast", "Sega", 1998, 24, 31, 0xFF664214, 0xFFFFC878,
                "M18 10h28a8 8 0 0 1 8 8v28a8 8 0 0 1 -8 8h-28a8 8 0 0 1 -8 -8v-28a8 8 0 0 1 8 -8zM21 32a11 11 0 1 0 22 0a11 11 0 1 0 -22 0z",
            ),
            GameSystem(
                "snes", "SNES", "Nintendo", 1990, 42, 77, 0xFF34343D, 0xFFD3D3DE,
                "M18 21h28a12 12 0 0 1 12 12v0a12 12 0 0 1 -12 12h-28a12 12 0 0 1 -12 -12v0a12 12 0 0 1 12 -12zM17 27l0 12M11 33l12 0M40 36a3 3 0 1 0 6 0a3 3 0 1 0 -6 0zM47 30a3 3 0 1 0 6 0a3 3 0 1 0 -6 0z",
            ),
            GameSystem(
                "nes", "NES", "Nintendo", 1983, 30, 41, 0xFF4A2A2A, 0xFFE8B4A0,
                "M11 20h42a3 3 0 0 1 3 3v20a3 3 0 0 1 -3 3h-42a3 3 0 0 1 -3 -3v-20a3 3 0 0 1 3 -3zM8 30l48 0M15 34h8a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-8a1 1 0 0 1 -1 -1v-4a1 1 0 0 1 1 -1zM34 37l16 0",
            ),
            GameSystem(
                "n64", "Nintendo 64", "Nintendo", 1996, 18, 35, 0xFF1F4A33, 0xFF8FE0B0,
                "M8 44L14 26Q16 22 21 22H43Q48 22 50 26L56 44Q56 48 52 48H44L38 38H26L20 48H12Q8 48 8 44Z",
            ),
            GameSystem(
                "gba", "Game Boy Advance", "Nintendo", 2001, 35, 52, 0xFF3D2A5C, 0xFFC9A8FF,
                "M14 21h36a8 8 0 0 1 8 8v8a8 8 0 0 1 -8 8h-36a8 8 0 0 1 -8 -8v-8a8 8 0 0 1 8 -8zM24 25h16a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-16a2 2 0 0 1 -2 -2v-12a2 2 0 0 1 2 -2zM13 29l0 8M9 33l8 0M47 31a2 2 0 1 0 4 0a2 2 0 1 0 -4 0zM50 37a2 2 0 1 0 4 0a2 2 0 1 0 -4 0z",
            ),
            GameSystem(
                "saturn", "Saturn", "Sega", 1994, 12, 19, 0xFF2A3A55, 0xFFA8C8FF,
                "M11 32a21 21 0 1 0 42 0a21 21 0 1 0 -42 0zM25 32a7 7 0 1 0 14 0a7 7 0 1 0 -14 0zM11 32l14 0",
            ),
            GameSystem(
                "genesis", "Genesis", "Sega", 1988, 40, 58, 0xFF2A2A2A, 0xFFC8C8C8,
                "M11 28h42a3 3 0 0 1 3 3v12a3 3 0 0 1 -3 3h-42a3 3 0 0 1 -3 -3v-12a3 3 0 0 1 3 -3zM24 18h16a2 2 0 0 1 2 2v6a2 2 0 0 1 -2 2h-16a2 2 0 0 1 -2 -2v-6a2 2 0 0 1 2 -2zM14 37l10 0",
            ),
            GameSystem(
                "windows", "Windows", "Winlator", 1995, 16, 44, 0xFF1F3A5C, 0xFF9CC8FF,
                "M11 12h42a3 3 0 0 1 3 3v24a3 3 0 0 1 -3 3h-42a3 3 0 0 1 -3 -3v-24a3 3 0 0 1 3 -3zM24 54l16 0M32 42l0 12",
            ),
            GameSystem(
                "android", "Android", "Google", 2008, 40, 23, 0xFF274427, 0xFFA6E39B,
                "M25 7h14a6 6 0 0 1 6 6v38a6 6 0 0 1 -6 6h-14a6 6 0 0 1 -6 -6v-38a6 6 0 0 1 6 -6zM28 13l8 0M29.5 49a2.5 2.5 0 1 0 5.0 0a2.5 2.5 0 1 0 -5.0 0z",
            ),
            GameSystem(
                GameSystem.ALL_ID, "All games", "", 0, 575, 1160, 0xFF3A2F14, 0xFFE8B65C,
                "M14 10h11a4 4 0 0 1 4 4v11a4 4 0 0 1 -4 4h-11a4 4 0 0 1 -4 -4v-11a4 4 0 0 1 4 -4zM39 10h11a4 4 0 0 1 4 4v11a4 4 0 0 1 -4 4h-11a4 4 0 0 1 -4 -4v-11a4 4 0 0 1 4 -4zM14 35h11a4 4 0 0 1 4 4v11a4 4 0 0 1 -4 4h-11a4 4 0 0 1 -4 -4v-11a4 4 0 0 1 4 -4zM39 35h11a4 4 0 0 1 4 4v11a4 4 0 0 1 -4 4h-11a4 4 0 0 1 -4 -4v-11a4 4 0 0 1 4 -4z",
            ),
        )
}
