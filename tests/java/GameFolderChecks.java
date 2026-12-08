package io.github.cihuyakz.starling.extras;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

/**
 * GameFolder's rules on real files, run by tests/test_android_game_folder.py with an empty folder
 * to work in. Exits with a message at the first rule broken. Prints "symlinks skipped" where the
 * system does not let this process make a link.
 */
public final class GameFolderChecks {
    private interface Action {
        void run() throws IOException;
    }

    private static void check(boolean holds, String rule) {
        if (!holds) {
            System.err.println("broken: " + rule);
            System.exit(1);
        }
    }

    private static void refused(String rule, Action action) {
        try {
            action.run();
        } catch (IOException e) {
            return;
        }
        check(false, rule);
    }

    private static File write(File file, String text) throws IOException {
        file.getParentFile().mkdirs();
        Files.write(file.toPath(), text.getBytes(StandardCharsets.UTF_8));
        return file;
    }

    private static String read(File file) throws IOException {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    public static void main(String[] args) throws IOException {
        File work = new File(args[0]);
        choosing(new File(work, "choose"));
        ids(new File(work, "ids"));
        opening(new File(work, "opening"));
        ownFiles(new File(work, "own"));
        wardrobeImages(new File(work, "wardrobe"));
        sharedFolder(new File(work, "shared"));
        legacyMigration(new File(work, "migration"));
        links(new File(work, "links"));
        System.out.println("ok");
    }

    private static void wardrobeImages(File root) throws IOException {
        File image = write(new File(root, "game-wardrobe/images/local.png"), "image");
        write(new File(root, "game-wardrobe/cloud/cached.png"), "cache");
        write(new File(root, "game-wardrobe/wardrobe.json"), "index");
        GameFolder folder = new GameFolder(root, true);
        check("starling-extras/game-wardrobe/images/local.png".equals(folder.idOf(image)),
                "the wardrobe images have document IDs");
        check(folder.children("starling-extras/game-wardrobe").equals(
                Arrays.asList("starling-extras/game-wardrobe/images")), "only local images are exposed");
        check(folder.idOf(new File(root, "skins")) != null, "the separate skins folder can open");
    }

    /** Follows android.rs game_folder, and never makes the shared folder itself. */
    private static void choosing(File work) throws IOException {
        File own = new File(work, "files");
        File shared = new File(work, "StarlingExtras");
        own.mkdirs();
        check(!GameFolder.choose(own, null).takesNew(GameFolder.ROOT), "not allowed: own files");
        check(!GameFolder.choose(own, shared.getPath()).takesNew(GameFolder.ROOT),
                "allowed, no folder yet: own files");
        check(!shared.exists(), "the shared folder is the game's to make");
        shared.mkdirs();
        check(GameFolder.choose(own, shared.getPath()).takesNew(GameFolder.ROOT),
                "nothing to move: the shared folder");
        write(new File(own, "options.txt"), "");
        check(!GameFolder.choose(own, shared.getPath()).takesNew(GameFolder.ROOT),
                "files not moved yet: own files");
        write(new File(shared, "options.txt"), "");
        check(GameFolder.choose(own, shared.getPath()).takesNew(GameFolder.ROOT),
                "files moved: the shared folder");
    }

    /** Ids that leave the folder or are not canonical, for either kind of folder. */
    private static void ids(File work) throws IOException {
        File root = new File(work, "root");
        write(new File(root, "saves/World/level.dat"), "world");
        write(new File(work, "secret"), "secret");
        for (boolean ownFiles : new boolean[] {false, true}) {
            final GameFolder folder = new GameFolder(root, ownFiles);
            for (final String id : new String[] {
                "", "/", "x", "..", "starlingx", "starling-extras/", "starling-extras//saves", "starling-extras/.",
                "starling-extras/..", "starling-extras/../secret", "starling-extras/./saves", "starling-extras/saves/",
                "starling-extras/saves/..", "starling-extras/saves/../../secret", "starling-extras/saves/World/../..",
                "starling-extras/saves\\..\\..\\secret", "starling-extras/sa\0ves", "/starling/saves",
            }) {
                refused("the id \"" + id + "\" is out", new Action() {
                    @Override
                    public void run() throws IOException {
                        folder.file(id);
                    }
                });
            }
            check(folder.file("starling-extras/saves/World/level.dat").isFile(), "a world's file is in");
            check(folder.isChild("starling-extras", "starling-extras/saves/World"), "a child");
            check(folder.isChild("starling-extras/saves", "starling-extras/saves/World"), "a child");
            check(!folder.isChild("starling-extras/saves", "starling-extras/savesX/World"), "another folder");
            check(!folder.isChild("starling-extras/saves", "starling-extras/saves"), "not its own child");
            check(!folder.isChild("starling-extras/saves", "starling-extras/saves/../resourcepacks"), "out");
            check(!folder.isChild("../x", "../x/y"), "out");
            check(folder.path(null, "starling-extras/saves/World").equals(
                    Arrays.asList("starling-extras", "starling-extras/saves", "starling-extras/saves/World")), "the path");
            check(folder.path("starling-extras/saves", "starling-extras/saves/World").equals(
                    Arrays.asList("starling-extras/saves", "starling-extras/saves/World")), "a path from a tree");
            check(folder.path(null, "starling-extras").equals(Arrays.asList("starling-extras")), "the root's");
            refused("no path from elsewhere", new Action() {
                @Override
                public void run() throws IOException {
                    folder.path("starling-extras/resourcepacks", "starling-extras/saves/World");
                }
            });
        }
    }

    /** The game's own paths as the documents the Files app opens on (StarlingExtrasActivity.openFolder). */
    private static void opening(File work) throws IOException {
        File root = new File(work, "root");
        write(new File(root, "resourcepacks/pack.zip"), "pack");
        write(new File(root, "accounts/account.json"), "token");
        write(new File(work, "rootx/other"), "other");
        for (boolean ownFiles : new boolean[] {false, true}) {
            GameFolder folder = new GameFolder(root, ownFiles);
            check(GameFolder.ROOT.equals(folder.idOf(root)), "the folder itself");
            check("starling-extras/resourcepacks".equals(folder.idOf(new File(root, "resourcepacks"))),
                    "a folder in it");
            check("starling-extras/resourcepacks".equals(
                    folder.idOf(new File(root, "saves/../resourcepacks"))), "a path with ..");
            check("starling-extras/shaderpacks".equals(folder.idOf(new File(root, "shaderpacks"))),
                    "one not made yet");
            check(folder.idOf(work) == null, "the folder above");
            check(folder.idOf(new File(work, "rootx")) == null, "a name that starts the same");
            check(folder.idOf(new File(root, "../rootx/other")) == null, "out by ..");
        }
        check(new GameFolder(root, false).idOf(new File(root, "accounts")) != null,
                "shared storage is all the player's");
        check(new GameFolder(root, true).idOf(new File(root, "accounts")) == null,
                "the app's own sign-ins are not shown");
        check(new GameFolder(root, true).idOf(new File(root, "sunrise-native-mods")) == null,
                "nor its native mods' folder: the game offers the Starling Extras folder for it");
    }

    /** The app's own files: their sign-ins and builds out of reach, the top's names fixed. */
    private static void ownFiles(File root) throws IOException {
        final GameFolder folder = new GameFolder(root, true);
        write(new File(root, "accounts/account.json"), "token");
        write(new File(root, "native/game.so"), "code");
        write(new File(root, "sunrise-control.json"), "secret");
        write(new File(root, "options.txt"), "options");
        write(new File(root, "saves/World/level.dat"), "world");
        for (final String id : new String[] {
            "starling-extras/accounts", "starling-extras/accounts/account.json", "starling-extras/native/game.so",
            "starling-extras/sunrise-control.json", "starling-extras/moved-to-shared", "starling-extras/.sunrise-cache",
        }) {
            refused(id + " is private", new Action() {
                @Override
                public void run() throws IOException {
                    folder.file(id);
                }
            });
        }
        List<String> top = folder.children("starling-extras");
        check(top.contains("starling-extras/options.txt") && top.contains("starling-extras/saves"), "listed");
        for (String made : new String[] {"resourcepacks", "shaderpacks", "sunrise-mods"}) {
            check(top.contains("starling-extras/" + made), made + " is made to copy into");
        }
        check(!top.contains("starling-extras/accounts") && !top.contains("starling-extras/native")
                && !top.contains("starling-extras/sunrise-control.json"), "the private ones are not listed");
        check(!new File(root, "logs").exists() && !new File(root, "crash-reports").exists(),
                "the game makes its own logs folders");
        write(new File(root, "logs/latest.log"), "log");
        write(new File(root, "crash-reports/crash-1.txt"), "crash");
        top = folder.children("starling-extras");
        check(top.contains("starling-extras/logs") && top.contains("starling-extras/crash-reports"), "logs listed");
        check(!top.contains("starling-extras/accounts") && !top.contains("starling-extras/native"),
                "still no accounts or native builds");
        check(folder.children("starling-extras/logs").contains("starling-extras/logs/latest.log"), "a log listed");
        check(read(folder.file("starling-extras/logs/latest.log")).equals("log"), "a log read");
        check(read(folder.file("starling-extras/crash-reports/crash-1.txt")).equals("crash"), "a crash read");
        for (final String id : new String[] {"starling-extras/logs", "starling-extras/crash-reports"}) {
            check(folder.fixed(id), id + " is fixed");
            refused(id + " keeps its name", new Action() {
                @Override
                public void run() throws IOException {
                    folder.rename(id, "accounts");
                }
            });
            refused(id + " stays", new Action() {
                @Override
                public void run() throws IOException {
                    folder.delete(id);
                }
            });
        }
        check(new File(root, "logs/latest.log").isFile()
                && new File(root, "crash-reports/crash-1.txt").isFile(), "not deleted");
        refused("no way from the logs to the accounts", new Action() {
            @Override
            public void run() throws IOException {
                folder.file("starling-extras/logs/../accounts/account.json");
            }
        });
        check(!folder.takesNew("starling-extras") && folder.takesNew("starling-extras/saves"), "the top is closed");
        refused("nothing new at the top", new Action() {
            @Override
            public void run() throws IOException {
                folder.create("starling-extras", "accounts", true);
            }
        });
        check(folder.fixed("starling-extras/saves") && folder.fixed("starling-extras/options.txt"), "fixed");
        check(!folder.fixed("starling-extras/saves/World"), "a world is the player's");
        refused("the top keeps its names", new Action() {
            @Override
            public void run() throws IOException {
                folder.rename("starling-extras/saves", "accounts");
            }
        });
        refused("the top stays", new Action() {
            @Override
            public void run() throws IOException {
                folder.delete("starling-extras/saves");
            }
        });
        refused("no way out by a new name", new Action() {
            @Override
            public void run() throws IOException {
                folder.rename("starling-extras/saves/World", "../../accounts");
            }
        });
        refused("no way out by a new document", new Action() {
            @Override
            public void run() throws IOException {
                folder.create("starling-extras/saves", "../../accounts/new", false);
            }
        });
        String copy = folder.create("starling-extras/saves", "Copied", true);
        check(new File(root, "saves/Copied").isDirectory() && copy.equals("starling-extras/saves/Copied"),
                "a world copied in");
        check(read(new File(root, "accounts/account.json")).equals("token"), "accounts untouched");
    }

    /** The shared folder: all of it the player's, nothing lost to a name. */
    private static void sharedFolder(File root) throws IOException {
        final GameFolder folder = new GameFolder(root, false);
        root.mkdirs();
        check(folder.takesNew("starling-extras") && folder.fixed("starling-extras"), "the root stays, takes new");
        check(!folder.fixed("starling-extras/saves"), "the rest is the player's");
        check(folder.create("starling-extras", "pack.zip", false).equals("starling-extras/pack.zip"), "new file");
        write(new File(root, "pack.zip"), "first");
        check(folder.create("starling-extras", "pack.zip", false).equals("starling-extras/pack (1).zip"),
                "a taken name gets another");
        check(folder.create("starling-extras", "pack.zip", false).equals("starling-extras/pack (2).zip"),
                "and another");
        check(read(new File(root, "pack.zip")).equals("first"), "not written over");
        check(folder.create("starling-extras", "saves", true).equals("starling-extras/saves"), "new folder");
        check(folder.create("starling-extras", "saves", true).equals("starling-extras/saves (1)"), "taken too");
        check(folder.create("starling-extras", ".nomedia", false).equals("starling-extras/.nomedia"), "a dot file");
        check(folder.create("starling-extras", ".nomedia", false).equals("starling-extras/.nomedia (1)"),
                "a dot is no extension");
        for (final String name : new String[] {"", ".", "..", "a/b", "../x", "a\\b", "a\0b"}) {
            refused("the name \"" + name + "\" is out", new Action() {
                @Override
                public void run() throws IOException {
                    folder.create("starling-extras", name, false);
                }
            });
            refused("the name \"" + name + "\" is out", new Action() {
                @Override
                public void run() throws IOException {
                    folder.rename("starling-extras/pack.zip", name);
                }
            });
        }
        refused("not into a file", new Action() {
            @Override
            public void run() throws IOException {
                folder.create("starling-extras/pack.zip", "x", false);
            }
        });
        refused("a rename does not write over", new Action() {
            @Override
            public void run() throws IOException {
                folder.rename("starling-extras/pack (1).zip", "pack.zip");
            }
        });
        check(read(new File(root, "pack.zip")).equals("first"), "still the first");
        check(folder.rename("starling-extras/pack (1).zip", "other.zip").equals("starling-extras/other.zip"),
                "renamed");
        check(new File(root, "other.zip").isFile() && !new File(root, "pack (1).zip").exists(),
                "renamed on disk");
        write(new File(root, "saves/World/region/r.0.0.mca"), "chunks");
        check(folder.rename("starling-extras/saves/World", "Renamed").equals("starling-extras/saves/Renamed"),
                "a folder renamed");
        check(new File(root, "saves/Renamed/region/r.0.0.mca").isFile(), "with what it holds");
        folder.delete("starling-extras/other.zip");
        check(!new File(root, "other.zip").exists(), "a file deleted");
        folder.delete("starling-extras/saves/Renamed");
        check(!new File(root, "saves/Renamed").exists(), "a full folder deleted");
        check(new File(root, "saves").isDirectory(), "not its parent");
        refused("the root stays", new Action() {
            @Override
            public void run() throws IOException {
                folder.delete("starling-extras");
            }
        });
        refused("the root keeps its name", new Action() {
            @Override
            public void run() throws IOException {
                folder.rename("starling-extras", "other");
            }
        });
        refused("nothing to delete", new Action() {
            @Override
            public void run() throws IOException {
                folder.delete("starling-extras/none");
            }
        });
    }

    private static void legacyMigration(File work) throws IOException {
        File storage = new File(work, "storage");
        File oldPublic = new File(storage, "Starling");
        File oldPreview = new File(storage, "StarlingPreview");
        File oldDev = new File(storage, "StarlingDev");
        File oldSpaced = new File(storage, "Starling Extras");
        File destination = new File(storage, "StarlingExtras");

        write(new File(oldPublic, "options.txt"), "public-options");
        write(new File(oldPublic, "saves/World/level.dat"), "public-world");
        write(new File(oldPublic, "resourcepacks/Pack.zip"), "public-pack");
        write(new File(oldPreview, "options.txt"), "preview-options");
        write(new File(oldPreview, "saves/World/level.dat"), "preview-world");
        write(new File(oldPreview, "saves/Other/level.dat"), "preview-other-world");
        write(new File(oldPreview, "resourcepacks/Pack.zip"), "preview-pack");
        write(new File(oldDev, "shaderpacks/OldShader.zip"), "dev-shader");
        write(new File(oldSpaced, "saves/PreviousRename/level.dat"), "spaced-folder-world");

        GameFolder.migrateLegacy(destination, oldSpaced, oldPublic, oldPreview, oldDev);

        check(read(new File(destination, "options.txt")).equals("public-options"),
                "the public settings become the shared settings");
        check(read(new File(destination, "saves/World/level.dat")).equals("public-world"),
                "the public world keeps its original name");
        check(read(new File(destination, "saves/World (from StarlingPreview)/level.dat"))
                        .equals("preview-world"),
                "the same-named preview world is preserved separately");
        check(read(new File(destination, "saves/Other/level.dat")).equals("preview-other-world"),
                "a preview-only world is moved without renaming");
        check(read(new File(destination, "resourcepacks/Pack (from StarlingPreview).zip"))
                        .equals("preview-pack"),
                "the same-named preview pack is preserved separately");
        check(read(new File(destination, "shaderpacks/OldShader.zip")).equals("dev-shader"),
                "old development data is preserved");
        check(read(new File(destination, "saves/PreviousRename/level.dat")).equals("spaced-folder-world"),
                "the previous spaced folder name is migrated too");
        check(!oldSpaced.exists() && !oldPublic.exists() && !oldPreview.exists() && !oldDev.exists(),
                "empty legacy roots are removed after their contents move");
    }

    /** A link in the folder is not followed by anything here. */
    private static void links(File work) throws IOException {
        File root = new File(work, "root");
        File outside = new File(work, "outside");
        write(new File(outside, "secret"), "secret");
        write(new File(root, "saves/World/level.dat"), "world");
        Path toFolder = new File(root, "saves/link").toPath();
        try {
            Files.createSymbolicLink(toFolder, outside.toPath().toAbsolutePath());
        } catch (IOException | UnsupportedOperationException e) {
            System.out.println("symlinks skipped");
            return;
        }
        Files.createSymbolicLink(new File(root, "saves/World/file-link").toPath(),
                new File(outside, "secret").toPath().toAbsolutePath());
        Files.createSymbolicLink(new File(root, "saves/World/folder-link").toPath(),
                outside.toPath().toAbsolutePath());
        final GameFolder folder = new GameFolder(root, false);
        for (final String id : new String[] {
            "starling-extras/saves/link", "starling-extras/saves/link/secret", "starling-extras/saves/World/file-link",
        }) {
            refused(id + " is a link", new Action() {
                @Override
                public void run() throws IOException {
                    folder.file(id);
                }
            });
        }
        check(!folder.children("starling-extras/saves").contains("starling-extras/saves/link"), "not listed");
        List<String> world = folder.children("starling-extras/saves/World");
        check(world.size() == 1 && world.contains("starling-extras/saves/World/level.dat"), "not listed");
        check(!folder.isChild("starling-extras", "starling-extras/saves/link/secret"), "not a child");
        refused("no new document through a link", new Action() {
            @Override
            public void run() throws IOException {
                folder.create("starling-extras/saves/link", "new", false);
            }
        });
        check(!new File(outside, "new").exists(), "nothing made outside");
        refused("no rename onto a link", new Action() {
            @Override
            public void run() throws IOException {
                folder.rename("starling-extras/saves/World", "link");
            }
        });
        refused("a link is no document to delete", new Action() {
            @Override
            public void run() throws IOException {
                folder.delete("starling-extras/saves/link");
            }
        });
        folder.delete("starling-extras/saves/World");
        check(!new File(root, "saves/World").exists(), "the folder with links deleted");
        check(read(new File(outside, "secret")).equals("secret"), "what they point to stays");
        // A folder swapped for a link: its top too.
        File swapped = new File(work, "swapped");
        Files.createSymbolicLink(swapped.toPath(), outside.toPath().toAbsolutePath());
        final GameFolder linked = new GameFolder(swapped, false);
        refused("a game folder that is a link", new Action() {
            @Override
            public void run() throws IOException {
                linked.file("starling-extras");
            }
        });
    }
}
