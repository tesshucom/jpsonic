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
 * (C) 2009 Sindre Mehus
 * (C) 2016 Airsonic Authors
 * (C) 2018 tesshucom
 */

package com.tesshu.jpsonic.infrastructure.scanner;

import static com.tesshu.jpsonic.infrastructure.db.DatabaseTimeTestUtils.now;
import static com.tesshu.jpsonic.service.ServiceMockUtils.mock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.lang.annotation.Documented;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import com.codahale.metrics.ConsoleReporter;
import com.codahale.metrics.MetricRegistry;
import com.codahale.metrics.Timer;
import com.tesshu.jpsonic.MusicFolderTestDataUtils;
import com.tesshu.jpsonic.TestCaseUtils;
import com.tesshu.jpsonic.domain.model.MusicFolder;
import com.tesshu.jpsonic.domain.model.ScanEvent;
import com.tesshu.jpsonic.domain.provider.resource.MusicFolderProvider;
import com.tesshu.jpsonic.domain.provider.resource.ScanLogProvider;
import com.tesshu.jpsonic.domain.provider.state.ScannerManager;
import com.tesshu.jpsonic.domain.registrar.MusicFolderRegistrar;
import com.tesshu.jpsonic.infrastructure.db.DatabaseTime;
import com.tesshu.jpsonic.infrastructure.db.DatabaseTimeTestUtils;
import com.tesshu.jpsonic.infrastructure.filesystem.FileOperations;
import com.tesshu.jpsonic.infrastructure.filesystem.ScanningExclusionPolicy;
import com.tesshu.jpsonic.infrastructure.filesystem.ScanningLibraryAccessPolicy;
import com.tesshu.jpsonic.infrastructure.language.JapaneseReadingUtils;
import com.tesshu.jpsonic.infrastructure.language.MetadataReadingProcessor;
import com.tesshu.jpsonic.infrastructure.settings.SKeys;
import com.tesshu.jpsonic.infrastructure.settings.SettingsFacade;
import com.tesshu.jpsonic.infrastructure.settings.SettingsFacadeBuilder;
import com.tesshu.jpsonic.persistence.NeedsDB;
import com.tesshu.jpsonic.persistence.api.entity.Album;
import com.tesshu.jpsonic.persistence.api.entity.MediaFile;
import com.tesshu.jpsonic.persistence.api.entity.MediaFile.MediaType;
import com.tesshu.jpsonic.persistence.api.repository.AlbumDao;
import com.tesshu.jpsonic.persistence.base.DaoHelper;
import com.tesshu.jpsonic.service.MediaFileService;
import com.tesshu.jpsonic.service.PlaylistService;
import com.tesshu.jpsonic.service.ServiceMockUtils;
import org.apache.commons.io.IOUtils;
import org.junit.Ignore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mockito;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

@ActiveProfiles("test")
@SuppressWarnings({ "PMD.TooManyStaticImports", "PMD.AvoidDuplicateLiterals" })
class ScannerManagerImplTest {

    private static final Logger LOG = LoggerFactory.getLogger(ScannerManagerImplTest.class);

    @Documented
    private @interface TryCancelDecisions {
        @interface Conditions {
            @interface IsScanning {
                @interface True {
                    @interface OwnLock {
                    }

                    @interface OthersLock {
                    }
                }

                @interface False {
                }
            }
        }

        @interface Result {
            @interface False {
            }

            @interface True {
            }
        }
    }

    @Documented
    private @interface IsOptionalProcessSkippableDecisions {

        @interface Conditions {
            @interface IgnoreFileTimestamps {
                @interface False {
                }

                @interface True {
                }
            }

            @interface LastScanEventType {
                @interface NotPresent {

                }

                @interface Present {
                    @interface ScanEventType {
                        @interface EqFinished {
                        }

                        @interface NeFinished {
                        }
                    }
                }
            }

            @interface FolderChangedSinceLastScan {
                @interface True {
                }

                @interface False {
                }
            }

        }

        @interface Result {
            @interface False {
            }

            @interface True {
            }
        }

    }

    @SuppressWarnings("PMD.SingularField") // pmd/pmd#4616
    @Nested
    class UnitTest {

        private SettingsFacade settingsFacade;
        private Indexer indexer;
        private IndexManager indexManager;
        private ArtistRecordDao artistRecordDao;
        private AlbumRecordDao albumRecordDao;
        private MediaFileService mediaFileService;
        private MediaFileRecordDao mediaFileRecordDao;
        private ScanLogProvider scanLogProvider;
        private ScanLogDao scanLogDao;
        private FolderStatisticsResister folderStatisticsResister;
        private ScannerStateServiceImpl scannerStateService;
        private MediaFileRecordStore mediaFileRecordStore;
        private ScanHelper scanHelper;
        private PreScanProcedure preScanProc;
        private DirectoryScanProcedure directoryScanProc;
        private FileMetadataScanProcedure fileMetaProc;
        private Id3MetadataScanProcedure id3MetaProc;
        private PostScanProcedure postScanProc;
        private ScannerManagerImpl scannerManager;
        private SortProcedureService sortProcedureService;

        @BeforeEach
        void setup() {
            settingsFacade = SettingsFacadeBuilder.create().build();
            init();
        }

        @Ignore
        void init() {
            indexManager = mock(IndexManager.class);
            indexer = mock(Indexer.class);
            mediaFileService = mock(MediaFileService.class);
            mediaFileRecordDao = mock(MediaFileRecordDao.class);
            artistRecordDao = mock(ArtistRecordDao.class);
            albumRecordDao = mock(AlbumRecordDao.class);
            scanLogProvider = mock(ScanLogProvider.class);
            scanLogDao = mock(ScanLogDao.class);
            folderStatisticsResister = mock(FolderStatisticsResister.class);

            scannerStateService = new ScannerStateServiceImpl(scanLogProvider,
                    DatabaseTimeTestUtils.createDatabaseTime());

            final MusicFolderProvider musicFolderProvider = mock(MusicFolderProvider.class);
            mediaFileRecordStore = new MediaFileRecordStore(mediaFileRecordDao, scannerStateService,
                    musicFolderProvider, albumRecordDao, settingsFacade,
                    mock(ScanningLibraryAccessPolicy.class), mock(ScanningExclusionPolicy.class),
                    indexer, mock(MusicIndexProviderImpl.class),
                    DatabaseTimeTestUtils.createDatabaseTime(), mediaFileRecordStore);
            final PlaylistService playlistService = mock(PlaylistService.class);
            final MusicIndexProviderImpl musicIndexProviderImpl = mock(
                    MusicIndexProviderImpl.class);
            final ScannerComparators scannerComparators = mock(ScannerComparators.class);
            final ThreadPoolTaskExecutor executor = mock(ThreadPoolTaskExecutor.class);
            sortProcedureService = mock(SortProcedureService.class);
            scanHelper = new ScanHelper(scannerStateService, settingsFacade, scanLogDao,
                    mediaFileRecordDao, indexer, mediaFileRecordStore);
            preScanProc = new PreScanProcedure(musicFolderProvider,
                    mock(MusicFolderRegistrarImpl.class), indexManager, mediaFileRecordDao,
                    artistRecordDao, scanHelper, mock(ApplicationEventPublisher.class));
            directoryScanProc = new DirectoryScanProcedure(mediaFileRecordDao, musicFolderProvider,
                    mediaFileRecordStore, scannerStateService, indexer, scanHelper);
            JapaneseReadingUtils readingUtils = new JapaneseReadingUtils(settingsFacade);
            MetadataReadingProcessor readingProcessor = new MetadataReadingProcessor(settingsFacade,
                    readingUtils);
            fileMetaProc = new FileMetadataScanProcedure(musicFolderProvider, indexer,
                    mediaFileRecordStore, mediaFileRecordDao, sortProcedureService,
                    scannerStateService, scanHelper, musicIndexProviderImpl, readingProcessor,
                    scannerComparators);
            GenreMasterProviderAdapter genreMasterProviderAdapter = mock(
                    GenreMasterProviderAdapter.class);
            id3MetaProc = new Id3MetadataScanProcedure(musicFolderProvider, indexer,
                    genreMasterProviderAdapter, mediaFileRecordStore, mediaFileRecordDao,
                    artistRecordDao, albumRecordDao, musicIndexProviderImpl, scannerComparators,
                    scanHelper);
            postScanProc = new PostScanProcedure(musicFolderProvider, indexManager, playlistService,
                    scanLogDao, folderStatisticsResister, scanHelper,
                    mock(ApplicationEventPublisher.class));
            scannerManager = new ScannerManagerImpl(settingsFacade, scannerStateService,
                    preScanProc, directoryScanProc, fileMetaProc, id3MetaProc, postScanProc,
                    scanHelper, scanLogProvider, executor);
        }

        @SuppressWarnings("PMD.UnitTestShouldIncludeAssert") // It doesn't seem to be able to
                                                             // capture
        @Test
        void testPodcast() throws URISyntaxException {
            indexManager = mock(IndexManager.class);
            indexer = mock(Indexer.class);
            Mockito.doNothing().when(indexManager).startIndexing();
            Path podcastPath = Path
                .of(ScannerManagerImplTest.class.getResource("/MEDIAS/Scan/Null").toURI());
            settingsFacade = SettingsFacadeBuilder
                .create()
                .withString(SKeys.podcast.folder, podcastPath.toString())
                .build();
            init();

            MediaFile mediaFile = new MediaFile();
            mediaFile.setPathString(podcastPath.toString());
            Mockito.when(mediaFileService.getMediaFile(podcastPath)).thenReturn(mediaFile);
            ThreadPoolTaskExecutor executor = mock(ThreadPoolTaskExecutor.class);
            scannerManager = new ScannerManagerImpl(settingsFacade, scannerStateService,
                    preScanProc, directoryScanProc, fileMetaProc, id3MetaProc, postScanProc,
                    scanHelper, scanLogProvider, executor);
            scannerManager.scanLibrary();
        }

        @Nested
        class SetCancelTest {

            @Test
            @TryCancelDecisions.Conditions.IsScanning.False
            @TryCancelDecisions.Result.False
            void c01() {
                assertFalse(scannerManager.isCancellationRequested());
                scannerManager.requestCancellation();
                assertFalse(scannerManager.isCancellationRequested());
            }

            @Test
            @TryCancelDecisions.Conditions.IsScanning.True.OwnLock
            @TryCancelDecisions.Result.True
            void c02() {
                scannerStateService.setReady();
                assertTrue(scannerStateService.tryScanningLock());
                assertTrue(scannerManager.isScanning());
                assertFalse(scannerManager.isCancellationRequested());
                scannerManager.requestCancellation();
                assertTrue(scannerManager.isCancellationRequested());
            }

            @Test
            @TryCancelDecisions.Conditions.IsScanning.True.OthersLock
            @TryCancelDecisions.Result.True
            void c03() throws InterruptedException {
                scannerStateService.setReady();
                ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
                executor.initialize();
                executor.submit(scannerStateService::tryScanningLock);
                Thread.sleep(50);
                assertTrue(scannerStateService.isScanning());
                assertFalse(scannerManager.isCancellationRequested());
                scannerManager.requestCancellation();
                assertTrue(scannerManager.isCancellationRequested());
                executor.shutdown();
            }
        }

        @Nested
        class GetLastScanEventTypeTest {

            /*
             * If scanning is in progress, recovery is expected, so previous results are not
             * returned.
             */
            @Test
            void testWithScanning() {
                scannerStateService.setReady();
                assertTrue(scannerStateService.tryScanningLock());
                assertTrue(scannerManager.getLastScanEventType().isEmpty());
            }

            /* No results are returned if a scan has not been run. */
            @Test
            void testNeverScanned() {
                assertFalse(scannerManager.isScanning());
                Mockito.when(scanLogProvider.isNeverScanned()).thenReturn(true);
                assertTrue(scannerManager.getLastScanEventType().isEmpty());
            }

            /*
             * A record may not have been recorded if the scan was interrupted by an
             * unchecked exception.
             */
            @Test
            void testNoRecords() {
                assertFalse(scannerManager.isScanning());
                Mockito.when(scanLogProvider.isNeverScanned()).thenReturn(false);
                assertFalse(scannerManager.getLastScanEventType().isEmpty());
                assertEquals(ScanEvent.Type.FAILED, scannerManager.getLastScanEventType().get());
            }

            /*
             * If the scan ran to completion, it would have logged FINISHED, DESTROYED, or
             * CANCELED.
             */
            @Test
            void testWithRecords() {
                assertFalse(scannerManager.isScanning());
                Mockito.when(scanLogProvider.isNeverScanned()).thenReturn(false);
                ScanEvent success = new ScanEvent(null, null, ScanEvent.Type.SUCCESS, 0L, 0L, 0L,
                        null, null);
                Mockito
                    .when(scanLogProvider.findLastScanAllStatuses())
                    .thenReturn(Arrays.asList(success));
                assertFalse(scannerManager.getLastScanEventType().isEmpty());
                assertEquals(ScanEvent.Type.SUCCESS, scannerManager.getLastScanEventType().get());
            }
        }

        @Nested
        class IsOptionalProcessSkippableTest {

            @Test
            @IsOptionalProcessSkippableDecisions.Conditions.IgnoreFileTimestamps.True
            @IsOptionalProcessSkippableDecisions.Result.False
            void c01() {
                settingsFacade = SettingsFacadeBuilder
                    .create()
                    .withBoolean(SKeys.musicFolder.scan.ignoreFileTimestamps, true)
                    .build();

                assertFalse(scannerManager.isOptionalProcessSkippable());
            }

            @Test
            @IsOptionalProcessSkippableDecisions.Conditions.IgnoreFileTimestamps.False
            @IsOptionalProcessSkippableDecisions.Conditions.LastScanEventType.NotPresent
            @IsOptionalProcessSkippableDecisions.Result.False
            void c02() {
                settingsFacade = SettingsFacadeBuilder
                    .create()
                    .withBoolean(SKeys.musicFolder.scan.ignoreFileTimestamps, false)
                    .build();

                Mockito.when(scanLogProvider.isNeverScanned()).thenReturn(true);
                assertFalse(scannerManager.isOptionalProcessSkippable());
            }

            @Test
            @IsOptionalProcessSkippableDecisions.Conditions.IgnoreFileTimestamps.False
            @IsOptionalProcessSkippableDecisions.Conditions.LastScanEventType.Present.ScanEventType.NeFinished
            @IsOptionalProcessSkippableDecisions.Result.False
            void c03() {
                settingsFacade = SettingsFacadeBuilder
                    .create()
                    .withBoolean(SKeys.musicFolder.scan.ignoreFileTimestamps, false)
                    .build();
                Mockito
                    .when(scanLogProvider.findLastScanAllStatuses())
                    .thenReturn(Arrays
                        .asList(new ScanEvent(null, null, ScanEvent.Type.CANCELED, null, null, null,
                                null, null)));

                assertFalse(scannerManager.isOptionalProcessSkippable());
            }

            @Test
            @IsOptionalProcessSkippableDecisions.Conditions.IgnoreFileTimestamps.False
            @IsOptionalProcessSkippableDecisions.Conditions.LastScanEventType.Present.ScanEventType.EqFinished
            @IsOptionalProcessSkippableDecisions.Conditions.FolderChangedSinceLastScan.True
            @IsOptionalProcessSkippableDecisions.Result.False
            void c04() {
                settingsFacade = SettingsFacadeBuilder
                    .create()
                    .withBoolean(SKeys.musicFolder.scan.ignoreFileTimestamps, false)
                    .build();
                Mockito
                    .when(scanLogProvider.findLastScanAllStatuses())
                    .thenReturn(Arrays
                        .asList(new ScanEvent(null, null, ScanEvent.Type.SUCCESS, null, null, null,
                                null, null)));
                Mockito.when(scanLogProvider.isFolderChangedSinceLastScan()).thenReturn(true);
                assertFalse(scannerManager.isOptionalProcessSkippable());
            }

            @Test
            @IsOptionalProcessSkippableDecisions.Conditions.IgnoreFileTimestamps.False
            @IsOptionalProcessSkippableDecisions.Conditions.LastScanEventType.Present.ScanEventType.EqFinished
            @IsOptionalProcessSkippableDecisions.Conditions.FolderChangedSinceLastScan.False
            @IsOptionalProcessSkippableDecisions.Result.True
            void c05() {
                settingsFacade = SettingsFacadeBuilder
                    .create()
                    .withBoolean(SKeys.musicFolder.scan.ignoreFileTimestamps, false)
                    .build();
                Mockito
                    .when(scanLogProvider.findLastScanAllStatuses())
                    .thenReturn(Arrays
                        .asList(new ScanEvent(null, null, ScanEvent.Type.SUCCESS, null, null, null,
                                null, null)));
                Mockito.when(scanLogProvider.isFolderChangedSinceLastScan()).thenReturn(false);
                assertTrue(scannerManager.isOptionalProcessSkippable());
            }
        }
    }

    @Nested
    @SpringBootTest
    @NeedsDB
    @DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
    class IntegrationTest {

        private final MetricRegistry metrics = new MetricRegistry();

        @Autowired
        private MusicFolderDao musicFolderDao;
        @Autowired
        private DaoHelper daoHelper;
        @Autowired
        private SettingsFacade settingsFacade;
        @Autowired
        private MusicFolderProvider musicFolderProvider;
        @Autowired
        private MusicFolderRegistrar musicFolderRegistrar;
        @Autowired
        private DatabaseTime databaseTime;
        @Autowired
        private MediaFileService mediaFileService;
        @Autowired
        private com.tesshu.jpsonic.persistence.api.repository.MediaFileDao mediaFileDao;
        @Autowired
        private MediaFileRecordDao mediaFileRecordDao;
        @Autowired
        private ArtistRecordDao artistRecordDao;
        @Autowired
        private AlbumDao albumDao;
        @Autowired
        private ScannerStateServiceImpl scannerStateService;
        @Autowired
        private ScanHelper scanHelper;
        @Autowired
        private PreScanProcedure preScanProc;
        @Autowired
        private DirectoryScanProcedure directoryScanProc;
        @Autowired
        private FileMetadataScanProcedure fileMetaProc;
        @Autowired
        private Id3MetadataScanProcedure id3MetaProc;
        @Autowired
        private PostScanProcedure postScanProc;
        @Autowired
        private ScanLogProvider scanLogProvider;

        private ScannerManager scannerManager;

        @BeforeEach
        void setup() {
            ThreadPoolTaskExecutor scanExecutor = ServiceMockUtils.mockNoAsyncTaskExecutor();
            scannerManager = new ScannerManagerImpl(settingsFacade, scannerStateService,
                    preScanProc, directoryScanProc, fileMetaProc, id3MetaProc, postScanProc,
                    scanHelper, scanLogProvider, scanExecutor);
        }

        /**
         * Tests the MediaScannerService by scanning the test media library into an
         * empty database.
         */
        @Test
        void testScanLibrary() {

            // Test case ported from a legacy server.

            musicFolderProvider
                .findAllMusicFolders()
                .forEach(musicFolder -> musicFolderDao.deleteMusicFolder(musicFolder.id()));
            MusicFolderTestDataUtils.getTestMusicFolders().forEach(folder -> {
                musicFolderRegistrar
                    .createMusicFolder(databaseTime.now(), folder.pathString(), folder.name(),
                            folder.enabled(), folder.archived());
            });

            Timer globalTimer = metrics
                .timer(MetricRegistry.name(ScannerManagerImplTest.class, "Timer.global"));

            try (Timer.Context globalTimerContext = globalTimer.time()) {
                TestCaseUtils.execScan(scannerManager);
                globalTimerContext.stop();
            }
            assertEquals(ScanEvent.Type.SUCCESS, scannerManager.getLastScanEventType().get());

            logRecords(TestCaseUtils.recordsInAllTables(daoHelper));

            // Music Folder Music must have 3 children
            List<MediaFileRecord> listeMusicChildren = mediaFileRecordDao
                .getChildrenOf(
                        Path.of(MusicFolderTestDataUtils.resolveMusicFolderPath()).toString());
            assertEquals(3, listeMusicChildren.size());
            // Music Folder Music2 must have 1 children
            List<MediaFile> listeMusic2Children = mediaFileDao
                .getChildrenOf(
                        Path.of(MusicFolderTestDataUtils.resolveMusic2FolderPath()).toString());
            assertEquals(1, listeMusic2Children.size());

            logArtistsAll();

            if (LOG.isInfoEnabled()) {
                LOG.info("--- *********************** ---");
                LOG.info("--- List of all albums ---");
                LOG.info("name#artist");
            }
            List<Album> allAlbums = albumDao
                .getAlphabeticalAlbums(0, Integer.MAX_VALUE, true, true,
                        musicFolderProvider.findAllMusicFolders());
            allAlbums.forEach(album -> {
                if (LOG.isInfoEnabled()) {
                    LOG.info(album.getName() + "#" + album.getArtist());
                }
            });
            assertEquals(5, allAlbums.size());

            if (LOG.isInfoEnabled()) {
                LOG.info("--- *********************** ---");
            }

            List<MediaFile> listeSongs = mediaFileDao
                .getSongsByGenre(Arrays.asList("Baroque Instrumental"), 0, 0,
                        musicFolderProvider.findAllMusicFolders(), Arrays.asList(MediaType.MUSIC));
            assertEquals(2, listeSongs.size());

            // display out metrics report
            try (ConsoleReporter reporter = ConsoleReporter
                .forRegistry(metrics)
                .convertRatesTo(TimeUnit.SECONDS)
                .convertDurationsTo(TimeUnit.MILLISECONDS)
                .build()) {
                reporter.report();
            }

            if (LOG.isInfoEnabled()) {
                LOG.info("End");
            }

            // Add below with Jpsonic. Whether MediaFile#folder is registered correctly.
            Map<String, MusicFolder> folders = musicFolderProvider
                .findAllMusicFolders()
                .stream()
                .collect(Collectors.toMap(MusicFolder::name, m -> m));
            Map<String, MediaFile> albums = mediaFileDao
                .getAlphabeticalAlbums(0, Integer.MAX_VALUE, false,
                        musicFolderProvider.findAllMusicFolders())
                .stream()
                .collect(Collectors.toMap(MediaFile::getName, m -> m));
            assertEquals(5, albums.size());
            assertEquals(folders.get("Music").pathString(), albums
                .get("_DIR_ Céline Frisch- Café Zimmermann - Bach- Goldberg Variations, Canons [Disc 1]")
                .getFolder());
            assertEquals(folders.get("Music").pathString(),
                    albums.get("_DIR_ Ravel - Chamber Music With Voice").getFolder());
            assertEquals(folders.get("Music").pathString(),
                    albums.get("_DIR_ Ravel - Complete Piano Works").getFolder());
            assertEquals(folders.get("Music").pathString(),
                    albums.get("_DIR_ Sackcloth 'n' Ashes").getFolder());
            assertEquals(folders.get("Music2").pathString(),
                    albums.get("_DIR_ chrome hoof - 2004").getFolder());
        }

        private void logRecords(Map<String, Integer> records) {
            if (LOG.isInfoEnabled()) {
                LOG.info("--- Report of records count per table ---");
            }
            records.keySet().forEach(tableName -> {
                if (LOG.isInfoEnabled()) {
                    LOG.info(tableName + " : " + records.get(tableName).toString());
                }
            });
            if (LOG.isInfoEnabled()) {
                LOG.info("--- *********************** ---");
            }
        }

        private void logArtistsAll() {
            if (LOG.isInfoEnabled()) {
                LOG.info("--- List of all artists ---");
                LOG.info("artistName#albumCount");
            }
            List<ArtistRecord> allArtists = artistRecordDao
                .getAlphabetialArtists(0, Integer.MAX_VALUE,
                        musicFolderProvider.findAllMusicFolders());
            allArtists.forEach(artist -> {
                if (LOG.isInfoEnabled()) {
                    LOG.info(artist.getName() + "#" + artist.getAlbumCount());
                }
            });
        }

        @Test
        void testSpecialCharactersInFilename(@TempDir Path tempDirPath) throws Exception {

            Path musicPath;
            try (InputStream resource = Thread
                .currentThread()
                .getContextClassLoader()
                .getResourceAsStream("MEDIAS/piano.mp3")) {
                assertNotNull(resource);
                String directoryName = "Muff1nman\u2019s \uFF0FMusic"; // Muff1nman’s ／Music
                String fileName = "Muff1nman\u2019s\uFF0FPiano.mp3"; // Muff1nman’s／Piano.mp3

                Path artistDir = Path.of(tempDirPath.toString(), directoryName);
                FileOperations.createDirectories(artistDir);

                musicPath = Path.of(artistDir.toString(), fileName);
                IOUtils.copy(resource, Files.newOutputStream(musicPath));
            }

            MusicFolder musicFolder = new MusicFolder(1, tempDirPath.toString(), "Music", true,
                    now(), 1, false);
            musicFolderRegistrar
                .createMusicFolder(databaseTime.now(), musicFolder.pathString(), musicFolder.name(),
                        musicFolder.enabled(), musicFolder.archived());

            TestCaseUtils.execScan(scannerManager);
            MediaFile mediaFile = mediaFileService.getMediaFile(musicPath);
            assertEquals(mediaFile.toPath(), musicPath);
            assertNotNull(mediaFile);
        }

        @Test
        void testNeverScanned() {
            assertFalse(scannerManager.neverScanned());
        }

        @Test
        void testMusicBrainzReleaseIdTag() {

            // Add the "Music3" folder to the database
            Path musicFolderPath = Path.of(MusicFolderTestDataUtils.resolveMusic3FolderPath());
            MusicFolder musicFolder = new MusicFolder(1, musicFolderPath.toString(), "Music3", true,
                    now(), 1, false);
            musicFolderRegistrar
                .createMusicFolder(databaseTime.now(), musicFolder.pathString(), musicFolder.name(),
                        musicFolder.enabled(), musicFolder.archived());
            TestCaseUtils.execScan(scannerManager);

            // Retrieve the "Music3" folder from the database to make
            // sure that we don't accidentally operate on other folders
            // from previous tests.
            MusicFolder musicFolder2 = musicFolderProvider
                .findAllMusicFolders()
                .stream()
                .filter(f -> musicFolder.pathString().equals(f.pathString()))
                .findFirst()
                .get();
            List<MusicFolder> folders = new ArrayList<>();
            folders.add(musicFolder2);

            // Test that the artist is correctly imported
            List<ArtistRecord> allArtists = artistRecordDao
                .getAlphabetialArtists(0, Integer.MAX_VALUE, folders);
            assertEquals(1, allArtists.size());
            ArtistRecord artist = allArtists.get(0);
            assertEquals("TestArtist", artist.getName());
            assertEquals(1, artist.getAlbumCount());

            // Test that the album is correctly imported, along with its MusicBrainz release
            // ID
            List<Album> allAlbums = albumDao
                .getAlphabeticalAlbums(0, Integer.MAX_VALUE, true, true, folders);
            assertEquals(1, allAlbums.size());
            Album album = allAlbums.get(0);
            assertEquals("TestAlbum", album.getName());
            assertEquals("TestArtist", album.getArtist());
            assertEquals(1, album.getSongCount());
            assertEquals("0820752d-1043-4572-ab36-2df3b5cc15fa", album.getMusicBrainzReleaseId());
            assertEquals(musicFolderPath.resolve("TestAlbum").toString(), album.getPath());

            // Test that the music file is correctly imported, along with its MusicBrainz
            // release ID and recording ID
            List<MediaFile> albumFiles = mediaFileDao.getChildrenOf(allAlbums.get(0).getPath());
            assertEquals(1, albumFiles.size());
            MediaFile file = albumFiles.get(0);
            assertEquals("Aria", file.getTitle());
            assertEquals("flac", file.getFormat());
            assertEquals("TestAlbum", file.getAlbumName());
            assertEquals("TestArtist", file.getArtist());
            assertEquals("TestArtist", file.getAlbumArtist());
            assertEquals(1, (long) file.getTrackNumber());
            assertEquals(2001, (long) file.getYear());
            assertEquals(album.getPath(), file.getParentPathString());
            assertEquals(Path.of(album.getPath()).resolve("01 - Aria.flac"), file.toPath());
            assertEquals("0820752d-1043-4572-ab36-2df3b5cc15fa", file.getMusicBrainzReleaseId());
            assertEquals("831586f4-56f9-4785-ac91-447ae20af633", file.getMusicBrainzRecordingId());
        }
    }

    @Nested
    class GetCurrentScanPhaseInfoTest {
        private SettingsFacade settingsFacade;
        private ScanHelper scanHelper;
        private PreScanProcedure preScanProc;
        private DirectoryScanProcedure directoryScanProc;
        private FileMetadataScanProcedure fileMetaProc;
        private Id3MetadataScanProcedure id3MetaProc;
        private PostScanProcedure postScanProc;
        private ScanLogProvider scanLogProvider;
        private ThreadPoolTaskExecutor executor;

        @BeforeEach
        void setup() {
            settingsFacade = SettingsFacadeBuilder.create().build();
            init();
        }

        @Ignore
        void init() {
            final ArtistRecordDao artistDao = mock(ArtistRecordDao.class);
            final SortProcedureService sortProcedureService = mock(SortProcedureService.class);
            final ScannerStateServiceImpl scannerStateService = mock(ScannerStateServiceImpl.class);
            final ScannerComparators scannerComparators = mock(ScannerComparators.class);
            final MediaFileRecordStore mediaFileRecordStore = mock(MediaFileRecordStore.class);
            final MediaFileRecordDao mediaFileRecordDao = mock(MediaFileRecordDao.class);
            final MusicFolderProvider musicFolderProvider = mock(MusicFolderProvider.class);
            final ScanLogDao scanLogDao = mock(ScanLogDao.class);
            final FolderStatisticsResister folderStatisticsResister = mock(
                    FolderStatisticsResister.class);
            scanLogProvider = mock(ScanLogProvider.class);
            final IndexManager indexManager = mock(IndexManager.class);
            final Indexer indexer = mock(Indexer.class);
            executor = mock(ThreadPoolTaskExecutor.class);

            final PlaylistService playlistService = mock(PlaylistService.class);
            final MusicIndexProviderImpl musicIndexProviderImpl = mock(
                    MusicIndexProviderImpl.class);
            scanHelper = mock(ScanHelper.class);
            preScanProc = new PreScanProcedure(musicFolderProvider,
                    mock(MusicFolderRegistrarImpl.class), indexManager, mediaFileRecordDao,
                    artistDao, scanHelper, mock(ApplicationEventPublisher.class));
            directoryScanProc = new DirectoryScanProcedure(mediaFileRecordDao, musicFolderProvider,
                    mediaFileRecordStore, scannerStateService, indexer, scanHelper);
            JapaneseReadingUtils readingUtils = new JapaneseReadingUtils(settingsFacade);
            MetadataReadingProcessor readingProcessor = new MetadataReadingProcessor(settingsFacade,
                    readingUtils);
            fileMetaProc = new FileMetadataScanProcedure(musicFolderProvider, indexer,
                    mediaFileRecordStore, mediaFileRecordDao, sortProcedureService,
                    scannerStateService, scanHelper, musicIndexProviderImpl, readingProcessor,
                    scannerComparators);
            GenreMasterProviderAdapter genreMasterProviderAdapter = mock(
                    GenreMasterProviderAdapter.class);
            id3MetaProc = new Id3MetadataScanProcedure(musicFolderProvider, indexer,
                    genreMasterProviderAdapter, mediaFileRecordStore, mediaFileRecordDao, artistDao,
                    mock(AlbumRecordDao.class), musicIndexProviderImpl, scannerComparators,
                    scanHelper);

            postScanProc = new PostScanProcedure(musicFolderProvider, indexManager, playlistService,
                    scanLogDao, folderStatisticsResister, scanHelper,
                    mock(ApplicationEventPublisher.class));
        }

        @Test
        void testgetCurrentScanPhaseInfo() {
            ScannerStateServiceImpl scannerStateService = mock(ScannerStateServiceImpl.class);
            ScannerManagerImpl mediaScannerService = new ScannerManagerImpl(settingsFacade,
                    scannerStateService, preScanProc, directoryScanProc, fileMetaProc, id3MetaProc,
                    postScanProc, scanHelper, scanLogProvider, executor);

            Mockito.when(scannerStateService.isScanning()).thenReturn(false);
            Mockito.when(scannerStateService.getLastEvent()).thenReturn(ScanEvent.Type.UNKNOWN);
            assertFalse(mediaScannerService.getCurrentScanPhaseInfo().isPresent());

            Mockito.when(scannerStateService.isScanning()).thenReturn(true);
            Mockito
                .when(scannerStateService.getLastEvent())
                .thenReturn(ScanEvent.Type.MUSIC_FOLDER_CHECK);
            Mockito
                .when(scanLogProvider.getScanEvents(Mockito.nullable(Instant.class)))
                .thenReturn(Collections.emptyList());
            assertTrue(mediaScannerService.getCurrentScanPhaseInfo().isPresent());
            mediaScannerService.getCurrentScanPhaseInfo().ifPresent(scanPhaseInfo -> {
                assertEquals(2, scanPhaseInfo.phase());
                assertEquals(22, scanPhaseInfo.phaseMax());
                assertEquals("PARSE_FILE_STRUCTURE", scanPhaseInfo.phaseName());
                assertEquals(0, scanPhaseInfo.thread());
            });

            Mockito.when(scannerStateService.isScanning()).thenReturn(true);
            Mockito
                .when(scannerStateService.getLastEvent())
                .thenReturn(ScanEvent.Type.SCANNED_COUNT);
            Mockito
                .when(scanLogProvider.getScanEvents(Mockito.nullable(Instant.class)))
                .thenReturn(Collections.emptyList());
            assertTrue(mediaScannerService.getCurrentScanPhaseInfo().isPresent());
            mediaScannerService.getCurrentScanPhaseInfo().ifPresent(scanPhaseInfo -> {
                assertEquals(2, scanPhaseInfo.phase());
                assertEquals(22, scanPhaseInfo.phaseMax());
                assertEquals("PARSE_FILE_STRUCTURE", scanPhaseInfo.phaseName());
                assertEquals(0, scanPhaseInfo.thread());
            });

            Mockito.when(scannerStateService.getLastEvent()).thenReturn(ScanEvent.Type.CHECKPOINT);
            Mockito
                .when(scanLogProvider.getScanEvents(Mockito.nullable(Instant.class)))
                .thenReturn(Collections.emptyList());
            assertTrue(mediaScannerService.getCurrentScanPhaseInfo().isPresent());
            mediaScannerService.getCurrentScanPhaseInfo().ifPresent(scanPhaseInfo -> {
                assertEquals(21, scanPhaseInfo.phase());
                assertEquals(22, scanPhaseInfo.phaseMax());
                assertEquals("AFTER_SCAN", scanPhaseInfo.phaseName());
                assertEquals(0, scanPhaseInfo.thread());
            });

            Mockito.when(scannerStateService.getLastEvent()).thenReturn(ScanEvent.Type.AFTER_SCAN);
            Mockito
                .when(scanLogProvider.getScanEvents(Mockito.nullable(Instant.class)))
                .thenReturn(Collections.emptyList());
            assertTrue(mediaScannerService.getCurrentScanPhaseInfo().isPresent());
            mediaScannerService.getCurrentScanPhaseInfo().ifPresent(scanPhaseInfo -> {
                assertEquals(21, scanPhaseInfo.phase());
                assertEquals(22, scanPhaseInfo.phaseMax());
                assertEquals("AFTER_SCAN", scanPhaseInfo.phaseName());
                assertEquals(0, scanPhaseInfo.thread());
            });

            Mockito.when(scannerStateService.getLastEvent()).thenReturn(ScanEvent.Type.AFTER_SCAN);
            Mockito
                .when(scanLogProvider.getScanEvents(Mockito.nullable(Instant.class)))
                .thenReturn(Collections.emptyList());
            assertTrue(mediaScannerService.getCurrentScanPhaseInfo().isPresent());
            mediaScannerService.getCurrentScanPhaseInfo().ifPresent(scanPhaseInfo -> {
                assertEquals(21, scanPhaseInfo.phase());
                assertEquals(22, scanPhaseInfo.phaseMax());
                assertEquals("AFTER_SCAN", scanPhaseInfo.phaseName());
                assertEquals(0, scanPhaseInfo.thread());
            });

            Mockito.when(scannerStateService.getLastEvent()).thenReturn(ScanEvent.Type.CANCELED);
            Mockito
                .when(scanLogProvider.getScanEvents(Mockito.nullable(Instant.class)))
                .thenReturn(Collections.emptyList());
            assertTrue(mediaScannerService.getCurrentScanPhaseInfo().isPresent());
            mediaScannerService.getCurrentScanPhaseInfo().ifPresent(scanPhaseInfo -> {
                assertEquals(-1, scanPhaseInfo.phase());
                assertEquals(-1, scanPhaseInfo.phaseMax());
                assertEquals("Semi Scan Proc", scanPhaseInfo.phaseName());
                assertEquals(-1, scanPhaseInfo.thread());
            });
        }
    }
}
