/*
 * This file is part of Jpsonic.
 *
 * Jpsonic is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Jpsonic is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>.
 *
 * (C) 2018 tesshucom
 */

package com.tesshu.jpsonic.infrastructure.scanner;

import static com.tesshu.jpsonic.infrastructure.db.DatabaseTimeTestUtils.now;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutionException;

import com.tesshu.jpsonic.TestCaseUtils;
import com.tesshu.jpsonic.domain.model.MusicFolder;
import com.tesshu.jpsonic.infrastructure.db.DatabaseTime;
import com.tesshu.jpsonic.infrastructure.filesystem.FileOperations;
import com.tesshu.jpsonic.persistence.api.entity.MediaFile;
import com.tesshu.jpsonic.persistence.api.repository.MediaFileDao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@SuppressWarnings("PMD.TooManyStaticImports")
class MediaScannerServiceImplFolderEnabledTest extends AbstractNeedsScan {

    private List<MusicFolder> musicFolders;
    private Path songPath;

    @Autowired
    private MediaFileDao mediaFileDao;
    @Autowired
    private MusicFolderRegistrarImpl musicFolderRegistrar;
    @Autowired
    private DatabaseTime databaseTime;

    @Override
    public List<MusicFolder> getMusicFolders() {
        return musicFolders;
    }

    @BeforeEach
    void setup(@TempDir Path tempDir) throws IOException, URISyntaxException {
        Path artist = Path.of(tempDir.toString(), "ARTIST");
        assertNotNull(FileOperations.createDirectories(artist));
        Path album = Path.of(artist.toString(), "ALBUM");
        assertNotNull(FileOperations.createDirectories(album));
        this.musicFolders = Arrays
            .asList(new MusicFolder(1, tempDir.toString(), "musicFolder1", true, now(), 1, false));
        Path sample = Path
            .of(ScannerManagerImplTest.class
                .getResource("/MEDIAS/Scan/Timestamp/ARTIST/ALBUM/sample.mp3")
                .toURI());
        this.songPath = Path.of(album.toString(), "sample.mp3");
        assertNotNull(Files.copy(sample, songPath));
        assertTrue(Files.exists(songPath));
        populateDatabase();
    }

    /**
     * Scan after Music folder is set to enable=false and rescan with enable=true
     * before cleanup. In this case, the previous record that has already been
     * registered but not deleted is reused. In this case the previous record that
     * was already registered but not deleted (enable=false) is reused. Retains play
     * counts etc, but becomes a performance barrier.
     */
    @Test
    void testRestoreUpdate()
            throws URISyntaxException, IOException, InterruptedException, ExecutionException {

        MediaFile song = mediaFileDao.getMediaFile(this.songPath.toString());
        assertEquals(this.songPath, song.toPath());
        assertTrue(song.isPresent());
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.initialize();

        executor
            .submit(() -> musicFolderRegistrar
                .updateEnabled(databaseTime.now(), musicFolders.get(0).id(), false))
            .get();

        TestCaseUtils.execScan(scannerManager);

        assertNull(mediaFileDao.getMediaFile(this.songPath.toString()));

        executor
            .submit(() -> musicFolderRegistrar
                .updateEnabled(databaseTime.now(), musicFolders.get(0).id(), true))
            .get();
        TestCaseUtils.execScan(scannerManager);

        song = mediaFileDao.getMediaFile(this.songPath.toString());
        assertEquals(this.songPath, song.toPath());
        assertTrue(song.isPresent());
        executor.shutdown();
    }
}
