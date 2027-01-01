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
 * (C) 2025 tesshucom
 */

package com.tesshu.jpsonic.infrastructure.scanner;

import static com.tesshu.jpsonic.infrastructure.db.DatabaseTimeTestUtils.now;
import static com.tesshu.jpsonic.service.ServiceMockUtils.mock;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;

import java.net.URISyntaxException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;

import com.tesshu.jpsonic.domain.model.MusicFolder;
import com.tesshu.jpsonic.domain.provider.resource.MusicFolderProvider;
import com.tesshu.jpsonic.infrastructure.settings.SKeys;
import com.tesshu.jpsonic.infrastructure.settings.SettingsFacade;
import com.tesshu.jpsonic.infrastructure.settings.SettingsFacadeBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.context.ApplicationEventPublisher;

class PreScanProcedureTest {

    @Nested
    class CheckMudicFoldersTest {

        private SettingsFacade settingsFacade;
        private MusicFolderProvider musicFolderProvider;
        private MusicFolderRegistrarImpl musicFolderRegistrar;
        private PreScanProcedure preScanProc;

        @BeforeEach
        void setup() {
            settingsFacade = SettingsFacadeBuilder.create().buildWithDefault();
            musicFolderProvider = mock(MusicFolderProvider.class);
            musicFolderRegistrar = mock(MusicFolderRegistrarImpl.class);
            final IndexManager indexManager = mock(IndexManager.class);
            final MediaFileRecordDao mediaFileRecordDao = mock(MediaFileRecordDao.class);
            final ScanHelper scanHelper = mock(ScanHelper.class);
            preScanProc = new PreScanProcedure(musicFolderProvider, musicFolderRegistrar,
                    indexManager, mediaFileRecordDao, mock(ArtistRecordDao.class), scanHelper,
                    mock(ApplicationEventPublisher.class));
        }

        @Test
        void testExistenceCheck() throws URISyntaxException {
            MusicFolder existingFolder = new MusicFolder(1,
                    Path
                        .of(PreScanProcedureTest.class.getResource("/MEDIAS/Music").toURI())
                        .toString(),
                    "Existing", true, now(), 1, false);
            List<MusicFolder> folders = Arrays.asList(existingFolder);
            Mockito.when(musicFolderProvider.findAllMusicFolders()).thenReturn(folders);
            Instant startDate = now();
            ScanContext context = new ScanContext(startDate,
                    settingsFacade.get(SKeys.musicFolder.scan.ignoreFileTimestamps),
                    settingsFacade.get(SKeys.podcast.folder),
                    settingsFacade.get(SKeys.advanced.sort.strict),
                    settingsFacade.get(SKeys.advanced.scanLog.useScanLog),
                    settingsFacade.get(SKeys.advanced.scanLog.scanLogRetention),
                    SKeys.advanced.scanLog.scanLogRetention.defaultValue(),
                    settingsFacade.get(SKeys.advanced.scanLog.useScanEvents),
                    settingsFacade.get(SKeys.advanced.scanLog.measureMemory));
            preScanProc.checkMusicFolders(context);

            Mockito
                .verify(musicFolderRegistrar, Mockito.never())
                .updateMusicFolder(startDate, existingFolder.id(), existingFolder.pathString(),
                        existingFolder.name(), existingFolder.enabled(), existingFolder.archived());

            MusicFolder notExistingFolder = new MusicFolder(2, existingFolder.pathString() + "99",
                    "Not existing", true, now(), 2, false);
            folders = Arrays.asList(existingFolder, notExistingFolder);
            Mockito.when(musicFolderProvider.findAllMusicFolders()).thenReturn(folders);

            preScanProc.checkMusicFolders(context);

            Mockito
                .verify(musicFolderRegistrar, Mockito.never())
                .updateMusicFolder(startDate, existingFolder.id(), existingFolder.pathString(),
                        existingFolder.name(), existingFolder.enabled(), existingFolder.archived());

            Mockito
                .verify(musicFolderRegistrar, Mockito.times(1))
                .updateEnabled(eq(startDate), anyInt(), anyBoolean());
            Mockito.clearInvocations(musicFolderProvider);

            MusicFolder existingFile = new MusicFolder(3,
                    Path
                        .of(PreScanProcedureTest.class.getResource("/MEDIAS/piano.mp3").toURI())
                        .toString(),
                    "Existing file", true, now(), 3, false);
            folders = Arrays.asList(existingFolder, notExistingFolder, existingFile);
            Mockito.when(musicFolderProvider.findAllMusicFolders()).thenReturn(folders);
            preScanProc.checkMusicFolders(context);
            Mockito
                .verify(musicFolderRegistrar, Mockito.never())
                .updateMusicFolder(eq(startDate), eq(existingFolder.id()),
                        eq(existingFolder.pathString()), eq(existingFolder.name()),
                        eq(existingFolder.enabled()), eq(existingFolder.archived()));
            Mockito
                .verify(musicFolderRegistrar, Mockito.never())
                .updateMusicFolder(eq(startDate), eq(notExistingFolder.id()),
                        eq(notExistingFolder.pathString()), eq(notExistingFolder.name()),
                        eq(notExistingFolder.enabled()), eq(notExistingFolder.archived()));
            Mockito
                .verify(musicFolderRegistrar, Mockito.never())
                .updateMusicFolder(startDate, existingFolder.id(), existingFolder.pathString(),
                        existingFolder.name(), existingFolder.enabled(), existingFolder.archived());
        }

        @Test
        void testOrderCheck() throws URISyntaxException {
            MusicFolder orderedFolder = new MusicFolder(1,
                    Path
                        .of(PreScanProcedureTest.class.getResource("/MEDIAS/Music").toURI())
                        .toString(),
                    "Ordered", true, now(), 1, false);
            List<MusicFolder> folders = Arrays.asList(orderedFolder);
            Mockito.when(musicFolderProvider.findAllMusicFolders()).thenReturn(folders);
            Instant startDate = now();
            ScanContext context = new ScanContext(startDate,
                    settingsFacade.get(SKeys.musicFolder.scan.ignoreFileTimestamps),
                    settingsFacade.get(SKeys.podcast.folder),
                    settingsFacade.get(SKeys.advanced.sort.strict),
                    settingsFacade.get(SKeys.advanced.scanLog.useScanLog),
                    settingsFacade.get(SKeys.advanced.scanLog.scanLogRetention),
                    SKeys.advanced.scanLog.scanLogRetention.defaultValue(),
                    settingsFacade.get(SKeys.advanced.scanLog.useScanEvents),
                    settingsFacade.get(SKeys.advanced.scanLog.measureMemory));

            preScanProc.checkMusicFolders(context);
            Mockito
                .verify(musicFolderRegistrar, Mockito.never())
                .updateOrder(any(Instant.class), anyInt(), anyInt());
            Mockito.clearInvocations(musicFolderProvider);

            MusicFolder notOrderedFolder1 = new MusicFolder(2,
                    Path
                        .of(PreScanProcedureTest.class.getResource("/MEDIAS/Music2").toURI())
                        .toString(),
                    "Music2", true, now(), -1, false);
            MusicFolder notOrderedFolder2 = new MusicFolder(3,
                    Path
                        .of(PreScanProcedureTest.class.getResource("/MEDIAS/Music3").toURI())
                        .toString(),
                    "Music3", true, now(), -1, false);

            folders = Arrays.asList(orderedFolder, notOrderedFolder1, notOrderedFolder2);
            Mockito.when(musicFolderProvider.findAllMusicFolders()).thenReturn(folders);
            preScanProc.checkMusicFolders(context);
            Mockito
                .verify(musicFolderRegistrar, Mockito.times(3))
                .updateOrder(any(Instant.class), anyInt(), anyInt());
        }
    }
}
