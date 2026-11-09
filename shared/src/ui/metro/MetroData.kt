package org.tetraploid.lumimultiplatform.ui.metro

import androidx.compose.ui.graphics.vector.ImageVector

/**
 * A filesystem entry shown in the Metroversal grid.
 *
 * [kind] decides how the tile is drawn. Files with a photographic preview carry
 * a [thumbnail] drawable name, everything else renders a type icon.
 */
enum class MetroFileKind {
    Folder,
    Image,
    Code,
    Text,
    Archive,
    Audio,
    Video,
    Binary,
    Config,
}

data class MetroTile(
    val name: String,
    val kind: MetroFileKind = MetroFileKind.Text,
    val thumbnail: String? = null,
    /** Shown in the list view and the info line. */
    val detail: String = "",
) {
    val isFolder: Boolean get() = kind == MetroFileKind.Folder

    var children: List<MetroTile> = emptyList()
        internal set

    companion object {
        fun folder(name: String, children: List<MetroTile> = emptyList()) =
            MetroTile(name, MetroFileKind.Folder).apply { this.children = children }
    }
}

/** One navigable location: the breadcrumb trail plus the entries it contains. */
data class MetroLocation(
    val crumbs: List<String>,
    val entries: List<MetroTile>,
)

object MetroData {

    val navItems: List<Pair<String, ImageVector>> = listOf(
        "Quick access" to MetroIcons.Lightning,
        "OneDrive" to MetroIcons.Cloud,
        "This PC" to MetroIcons.Monitor,
        "Local Disk (C:)" to MetroIcons.DriveStack,
        "Storage Disk (D:)" to MetroIcons.DriveFlat,
        "DVD Drive (E:)" to MetroIcons.DriveDisc,
        "Network" to MetroIcons.Network,
    )

    const val selectedNav = 2

    val bottomActions = listOf("Home", "Share", "View", "Picture")
    const val selectedBottom = 3

    // ---------------------------------------------------------------- images
    // The reference screenshot's picture library keeps its photo previews.

    private fun img(name: String, thumb: Int) =
        MetroTile(
            name,
            MetroFileKind.Image,
            if (thumb < 10) "thumb_0$thumb" else "thumb_$thumb",
            "JPEG image",
        )

    private val pictures: List<MetroTile> = listOf(
        img("cirque", 0), img("dly", 1), img("eye", 2), img("guardians", 3),
        img("hopscotch", 4), img("itsalwaysmay", 5), img("linesaredrawnweverywhere", 6),
        img("madnessstirs", 7), img("muse", 8), img("needleandthread", 9),
        img("sinkbeneath", 10), img("sleepless", 11), img("slowingtime", 12),
        img("squareroot", 13), img("steppingback", 14), img("summerexpedition", 15),
        img("tengri", 16), img("thefeelingsmutual", 17), img("treading", 18),
        img("waiting", 19),
    )

    // ---------------------------------------------------------------- source

    private fun code(name: String) = MetroTile(name, MetroFileKind.Code, detail = "Lumi source")
    private fun text(name: String) = MetroTile(name, MetroFileKind.Text, detail = "Text document")
    private fun cfg(name: String) = MetroTile(name, MetroFileKind.Config, detail = "Configuration")

    private val lumiSrc = MetroTile.folder(
        "src",
        listOf(
            code("main.lumi"), code("lexer.lumi"), code("parser.lumi"),
            code("bytecode.lumi"), code("vm.lumi"), code("stdlib.lumi"),
        ),
    )

    private val lumiQt = MetroTile.folder(
        "native",
        listOf(code("vm.android.lumi"), code("vm.desktop.lumi"), code("vm.wasm.lumi")),
    )

    private val lumiTests = MetroTile.folder(
        "tests",
        listOf(
            code("lexer_test.lumi"), code("parser_test.lumi"),
            code("vm_test.lumi"), code("bytecode_test.lumi"),
        ),
    )

    private val lumiDocs = MetroTile.folder(
        "docs",
        listOf(text("language.md"), text("bytecode.md"), text("embedding.md")),
    )

    private val lumiRepo = MetroTile.folder(
        "Lumi",
        listOf(
            lumiSrc,
            lumiQt,
            lumiTests,
            lumiDocs,
            code("build.lumi"),
            cfg("lumi.toml"),
            text("README.md"),
            MetroTile("CHANGELOG.md", MetroFileKind.Text, detail = "Markdown"),
        ),
    )

    private val compilerRepo = MetroTile.folder(
        "lumi-compiler",
        listOf(
            MetroTile.folder("src", listOf(code("Codegen.kt"), code("Optimizer.kt"), code("Linker.kt"))),
            MetroTile.folder("test", listOf(code("CodegenTest.kt"), code("LinkerTest.kt"))),
            code("build.gradle.kts"),
            cfg("settings.toml"),
        ),
    )

    private val editorRepo = MetroTile.folder(
        "lumi-editor",
        listOf(
            MetroTile.folder(
                "ui",
                listOf(
                    MetroTile.folder("metro", listOf(code("MetroChrome.kt"), code("MetroState.kt"))),
                    MetroTile.folder("editor", listOf(code("CodeEditor.kt"), code("Highlighter.kt"))),
                    code("EditorScreen.kt"),
                ),
            ),
            text("NOTES.md"),
            cfg("lumi.toml"),
        ),
    )

    private val projects = MetroTile.folder(
        "Projects",
        listOf(lumiRepo, compilerRepo, editorRepo, text("index.md")),
    )

    // ---------------------------------------------------------------- documents

    private val documents = MetroTile.folder(
        "Documents",
        listOf(
            MetroTile.folder(
                "Specs",
                listOf(
                    text("metro-ui.md"),
                    text("navigation.md"),
                    text("acrylic.md"),
                    MetroTile("api-reference.pdf", MetroFileKind.Text, detail = "PDF document"),
                ),
            ),
            MetroTile.folder(
                "Invoices",
                listOf(
                    MetroTile("2026-01.pdf", MetroFileKind.Text, detail = "PDF document"),
                    MetroTile("2026-02.pdf", MetroFileKind.Text, detail = "PDF document"),
                    MetroTile("2026-03.pdf", MetroFileKind.Text, detail = "PDF document"),
                ),
            ),
            text("meeting-notes.md"),
            text("todo.txt"),
            MetroTile("contract.docx", MetroFileKind.Text, detail = "Word document"),
        ),
    )

    // ---------------------------------------------------------------- downloads

    private val downloads = MetroTile.folder(
        "Downloads",
        listOf(
            MetroTile("lumi-sdk-1.4.0.zip", MetroFileKind.Archive, detail = "ZIP archive 18.2 MB"),
            MetroTile("metro-icons.zip", MetroFileKind.Archive, detail = "ZIP archive 2.4 MB"),
            MetroTile("wallpaper-pack.7z", MetroFileKind.Archive, detail = "7z archive 96 MB"),
            MetroTile("installer.msi", MetroFileKind.Binary, detail = "Windows installer"),
            MetroTile("lumi-vm.exe", MetroFileKind.Binary, detail = "Application 4.1 MB"),
            MetroTile("release-notes.pdf", MetroFileKind.Text, detail = "PDF document"),
            MetroTile.folder(
                "font-pack",
                listOf(
                    MetroTile("SegoeUI.ttf", MetroFileKind.Binary, detail = "TrueType font"),
                    MetroTile("Consolas.ttf", MetroFileKind.Binary, detail = "TrueType font"),
                ),
            ),
        ),
    )

    // ---------------------------------------------------------------- music

    private val music = MetroTile.folder(
        "Music",
        listOf(
            MetroTile.folder(
                "Neon Drift",
                listOf(
                    MetroTile("01 overture.flac", MetroFileKind.Audio, detail = "FLAC 04:12"),
                    MetroTile("02 skyline.flac", MetroFileKind.Audio, detail = "FLAC 03:48"),
                    MetroTile("03 afterglow.flac", MetroFileKind.Audio, detail = "FLAC 05:31"),
                ),
            ),
            MetroTile.folder(
                "Night Lane",
                listOf(
                    MetroTile("01 headlights.mp3", MetroFileKind.Audio, detail = "MP3 03:20"),
                    MetroTile("02 rain.mp3", MetroFileKind.Audio, detail = "MP3 04:05"),
                ),
            ),
            MetroTile("demo-take-3.wav", MetroFileKind.Audio, detail = "WAV 02:58"),
            MetroTile("cover.png", MetroFileKind.Image, "thumb_16", "PNG image"),
        ),
    )

    // ---------------------------------------------------------------- videos

    private val videos = MetroTile.folder(
        "Videos",
        listOf(
            MetroTile.folder(
                "Captures",
                listOf(
                    MetroTile("2026-10-12 21-04-11.mp4", MetroFileKind.Video, detail = "MP4 00:42"),
                    MetroTile("2026-10-14 18-22-03.mp4", MetroFileKind.Video, detail = "MP4 01:18"),
                ),
            ),
            MetroTile("metro-demo.mp4", MetroFileKind.Video, detail = "MP4 02:14"),
            MetroTile("vm-overview.mkv", MetroFileKind.Video, detail = "MKV 06:35"),
            MetroTile("trailer.mov", MetroFileKind.Video, detail = "MOV 00:58"),
        ),
    )

    // ---------------------------------------------------------------- pictures tree

    private val backgrounds = MetroTile.folder(
        "Backgrounds",
        listOf(img("cirque", 0), img("sinkbeneath", 10), img("steppingback", 14), img("summerexpedition", 15)),
    )

    private val cameraRoll = MetroTile.folder("Camera Roll", pictures.take(8))
    private val savedPictures = MetroTile.folder("Saved Pictures", pictures.drop(8).take(6))
    private val screenshots = MetroTile.folder("Screenshots", listOf(img("eye", 2), img("hopscotch", 4)))
    private val people = MetroTile.folder(
        "people",
        listOf(img("muse", 8), img("tengri", 16), img("waiting", 19)),
    )

    private val picturesRoot = MetroTile.folder(
        "Pictures",
        listOf(
            MetroTile.folder("Metroversal", pictures),
            people,
            backgrounds,
            cameraRoll,
            savedPictures,
            screenshots,
        ),
    )

    // ---------------------------------------------------------------- drives

    private val usersLgvp2 = MetroTile.folder(
        "LGVP2",
        listOf(picturesRoot, documents, downloads, music, videos),
    )

    private val cDrive = MetroTile.folder(
        "Local Disk (C:)",
        listOf(
            MetroTile.folder(
                "Program Files",
                listOf(
                    MetroTile.folder(
                        "Lumi",
                        listOf(
                            MetroTile("lumi-vm.exe", MetroFileKind.Binary, detail = "Application"),
                            MetroTile("runtime.dll", MetroFileKind.Binary, detail = "Library"),
                            MetroTile("ui.skia.dll", MetroFileKind.Binary, detail = "Library"),
                        ),
                    ),
                ),
            ),
            MetroTile.folder(
                "Users",
                listOf(
                    usersLgvp2,
                    MetroTile.folder("Public", listOf(text("shared.txt"), img("waiting", 19))),
                ),
            ),
            MetroTile.folder(
                "Windows",
                listOf(
                    MetroTile.folder(
                        "System32",
                        listOf(
                            MetroTile("kernel32.dll", MetroFileKind.Binary, detail = "Library"),
                            MetroTile("shell32.dll", MetroFileKind.Binary, detail = "Library"),
                        ),
                    ),
                    MetroTile.folder("Fonts", listOf(MetroTile("segoeui.ttf", MetroFileKind.Binary, detail = "TrueType font"))),
                ),
            ),
            MetroTile("pagefile.sys", MetroFileKind.Binary, detail = "System file"),
        ),
    )

    private val dDrive = MetroTile.folder(
        "Storage Disk (D:)",
        listOf(
            projects,
            MetroTile.folder(
                "Backups",
                listOf(
                    MetroTile("2026-09.zip", MetroFileKind.Archive, detail = "ZIP archive 240 MB"),
                    MetroTile("2026-10.zip", MetroFileKind.Archive, detail = "ZIP archive 255 MB"),
                ),
            ),
            MetroTile.folder("Media", listOf(videos, music)),
        ),
    )

    private val eDrive = MetroTile.folder(
        "DVD Drive (E:)",
        listOf(MetroTile.folder("VIDEO_TS", listOf(MetroTile("VTS_01_1.VOB", MetroFileKind.Video, detail = "VOB 1.0 GB")))),
    )

    // ---------------------------------------------------------------- others

    private val quickAccess = MetroTile.folder(
        "Quick access",
        listOf(picturesRoot, documents, downloads, projects, music),
    )

    private val oneDrive = MetroTile.folder(
        "OneDrive",
        listOf(
            MetroTile.folder("Documents", listOf(text("shared_notes.md"), cfg("sync.toml"))),
            MetroTile.folder("Pictures", pictures.take(6)),
            MetroTile.folder("Projects", listOf(lumiRepo)),
        ),
    )

    private val network = MetroTile.folder(
        "Network",
        listOf(
            MetroTile.folder("NAS-01", listOf(MetroTile.folder("Media", listOf(videos)))),
            MetroTile.folder("OFFICE-PC", listOf(MetroTile.folder("Shared", listOf(text("plan.md"))))),
        ),
    )

    private val thisPc = MetroTile.folder("This PC", listOf(cDrive, dDrive, eDrive))

    private val roots: Map<String, List<MetroTile>> = mapOf(
        "Quick access" to quickAccess.children,
        "OneDrive" to oneDrive.children,
        "This PC" to thisPc.children,
        "Local Disk (C:)" to cDrive.children,
        "Storage Disk (D:)" to dDrive.children,
        "DVD Drive (E:)" to eDrive.children,
        "Network" to network.children,
    )

    /** The location the reproduction opens on, mirroring the reference screenshot. */
    val initialLocation: MetroLocation =
        MetroLocation(listOf("This PC", "Pictures", "Metroversal"), pictures)

    fun rootFor(navLabel: String): MetroLocation =
        MetroLocation(listOf(navLabel), roots[navLabel].orEmpty())

    fun childLocation(parent: MetroLocation, tile: MetroTile): MetroLocation =
        MetroLocation(parent.crumbs + tile.name, tile.children)

    /** Resolve a breadcrumb click back to that ancestor's entries. */
    fun crumbLocation(current: MetroLocation, index: Int): MetroLocation {
        val crumbs = current.crumbs.subList(0, index + 1)
        return MetroLocation(crumbs, entriesFor(crumbs))
    }

    private fun entriesFor(crumbs: List<String>): List<MetroTile> {
        if (crumbs.isEmpty()) return emptyList()
        if (crumbs.size == 1) return roots[crumbs.first()].orEmpty()
        var entries = roots[crumbs.first()].orEmpty()
        for (name in crumbs.drop(1)) {
            val next = entries.firstOrNull { it.name == name && it.isFolder } ?: return emptyList()
            entries = next.children
        }
        return entries
    }
}
