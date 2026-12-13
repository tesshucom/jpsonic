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
 * (C) 2022 tesshucom
 */

package com.tesshu.jpsonic.infrastructure.scanner;

import static com.tesshu.jpsonic.infrastructure.db.DatabaseTimeTestUtils.now;
import static com.tesshu.jpsonic.service.ServiceMockUtils.mock;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.lessThan;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.annotation.Documented;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;

import com.tesshu.jpsonic.domain.provider.resource.MusicFolderProvider;
import com.tesshu.jpsonic.domain.provider.state.ScannerStateProvider;
import com.tesshu.jpsonic.infrastructure.db.DatabaseTime;
import com.tesshu.jpsonic.infrastructure.db.DatabaseTimeTestUtils;
import com.tesshu.jpsonic.infrastructure.filesystem.ScanningExclusionPolicy;
import com.tesshu.jpsonic.infrastructure.filesystem.ScanningLibraryAccessPolicy;
import com.tesshu.jpsonic.infrastructure.language.MetadataReadingProcessor;
import com.tesshu.jpsonic.infrastructure.settings.SKeys;
import com.tesshu.jpsonic.infrastructure.settings.SettingsFacade;
import com.tesshu.jpsonic.infrastructure.settings.SettingsFacadeBuilder;
import com.tesshu.jpsonic.service.metadata.MetaData;
import com.tesshu.jpsonic.service.metadata.MusicParser;
import com.tesshu.jpsonic.service.metadata.VideoParser;
import org.junit.Ignore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

@SuppressWarnings({ "PMD.TooManyStaticImports", "PMD.AvoidDuplicateLiterals" })
class MediaFileRecordStoreTest {

    /**
     * @deprecated Use {@link ScanConstants#FAR_PAST} instead.
     */
    @Deprecated(since = "115.3.0")
    private static final Instant FAR_PAST = Instant.EPOCH;

    private MediaFileRecordDao mediaFileRecordDao;
    private SettingsFacade settingsFacade;
    private ScanningLibraryAccessPolicy libraryAccessPolicy;
    private MediaFileRecordStore mediaFileRecordStore;
    private final DatabaseTime databaseTime = DatabaseTimeTestUtils.createDatabaseTime();

    @BeforeEach
    void setup() {
        settingsFacade = SettingsFacadeBuilder
            .create()
            .withString(SKeys.general.extension.videoFileTypes, null)
            .withString(SKeys.general.extension.musicFileTypes, "mp3")
            .withString(SKeys.general.extension.excludedCoverArt, null)
            .build();
        init();
    }

    @Ignore
    void init() {
        libraryAccessPolicy = mock(ScanningLibraryAccessPolicy.class);
        mediaFileRecordDao = mock(MediaFileRecordDao.class);
        MusicParser musicParser = new MusicParser(mock(MusicFolderProvider.class));
        MetadataReadingProcessor proc = mock(MetadataReadingProcessor.class);
        MediaFileParser mediaFileParser = new MediaFileParserImpl(musicParser,
                mock(VideoParser.class), proc);
        mediaFileRecordStore = new MediaFileRecordStore(mediaFileRecordDao,
                mock(ScannerStateProvider.class), mock(MusicFolderProvider.class),
                mock(AlbumRecordDao.class), settingsFacade, libraryAccessPolicy,
                new ScanningExclusionPolicy(settingsFacade), mock(Indexer.class),
                new MusicIndexProviderImpl(null, null, settingsFacade, proc), databaseTime,
                mediaFileParser);

        Mockito
            .when(libraryAccessPolicy.isInMediaLibrary(Mockito.any(Path.class)))
            .thenReturn(true);
    }

    private Path createPath(String path) throws URISyntaxException {
        return Path.of(MediaFileRecordStoreTest.class.getResource(path).toURI());
    }

    @Test
    void testGetLastModified() throws URISyntaxException, IOException {
        // Defaulte (Same as legacy). File modification date.
        Path path = createPath("/MEDIAS/Music2/_DIR_ chrome hoof - 2004/10 telegraph hill.mp3");
        // For scan flows in Scheme.LAST_MODIFIED, lastModified = the last modified date
        assertEquals(Files.getLastModifiedTime(path).toInstant().truncatedTo(ChronoUnit.MILLIS),
                mediaFileRecordStore.getLastModified(path));
    }

    @Documented
    private @interface CheckLastModifiedDecision {

        @interface Conditions {

            @interface IgnoreFileTimestamps {
                @interface True {
                }

                @interface False {

                }
            }

            @interface MediaFile {
                @interface Version {
                    @interface GtEqDaoVersion {
                    }

                    @interface LtDaoVersion {
                    }
                }

                @interface Changed {
                    @interface GtEqLastModified {
                    }

                    @interface LtLastModified {
                    }

                }

                @interface LastScanned {
                    @interface EqZeroDate {
                    }

                    @interface NeZeroDate {
                    }
                }
            }
        }

        @interface Result {
            @interface CreateOrUpdate {
                @interface True {
                }

                @interface False {
                }
            }
        }

    }

    @Nested
    class CheckLastModifiedTest {

        private Path dir;
        private final Instant scanStart = now();
        private static final String INDEX_STRING = "A B C D E F G H I J K L M N O P Q R S T U V W X-Z(XYZ)";

        @BeforeEach
        void setup() throws URISyntaxException {
            dir = Path.of(MediaFileRecordStoreTest.class.getResource("/MEDIAS/Music").toURI());
        }

        private MediaFileRecord createMediaFile(int version) {
            return new MediaFileRecord() {
                @Override
                int getVersion() {
                    return version;
                }
            };
        }

        @CheckLastModifiedDecision.Conditions.MediaFile.Version.LtDaoVersion
        @CheckLastModifiedDecision.Result.CreateOrUpdate.True
        @Test
        void c02() throws ExecutionException {
            settingsFacade = SettingsFacadeBuilder
                .create()
                .withBoolean(SKeys.musicFolder.scan.ignoreFileTimestamps, false)
                .withString(SKeys.general.index.indexString, INDEX_STRING)
                .withString(SKeys.general.extension.videoFileTypes, null)
                .withString(SKeys.general.extension.musicFileTypes, "mp3")
                .withString(SKeys.general.extension.excludedCoverArt, null)
                .build();
            init();

            MediaFileRecord mediaFileRecord = createMediaFile(MediaFileRecordDao.VERSION - 1);
            mediaFileRecord.setPathString(dir.toString());
            Mockito
                .when(mediaFileRecordDao.getMediaFile(mediaFileRecord.getPathString()))
                .thenReturn(mediaFileRecord);
            Mockito
                .when(mediaFileRecordDao.updateMediaFile(mediaFileRecord))
                .thenReturn(Optional.of(mediaFileRecord));

            try {
                mediaFileRecord.setChanged(Files.getLastModifiedTime(dir).toInstant());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }

            assertThat("mediaFile#version Lt MediaFileRecordDao.VERSION",
                    mediaFileRecord.getVersion(), lessThan(MediaFileRecordDao.VERSION));

            assertEquals(mediaFileRecord,
                    mediaFileRecordStore.checkLastModified(scanStart, mediaFileRecord).get());
            Mockito
                .verify(mediaFileRecordDao, Mockito.times(1))
                .updateMediaFile(Mockito.any(MediaFileRecord.class));
        }

        @CheckLastModifiedDecision.Conditions.MediaFile.Version.GtEqDaoVersion
        @CheckLastModifiedDecision.Conditions.IgnoreFileTimestamps.True
        @CheckLastModifiedDecision.Conditions.MediaFile.Changed.GtEqLastModified
        @CheckLastModifiedDecision.Conditions.MediaFile.LastScanned.EqZeroDate
        @CheckLastModifiedDecision.Result.CreateOrUpdate.True
        @Test
        void c03() throws ExecutionException, IOException {
            settingsFacade = SettingsFacadeBuilder
                .create()
                .withBoolean(SKeys.musicFolder.scan.ignoreFileTimestamps, true)
                .withString(SKeys.general.index.indexString, INDEX_STRING)
                .withString(SKeys.general.extension.videoFileTypes, null)
                .withString(SKeys.general.extension.musicFileTypes, "mp3")
                .withString(SKeys.general.extension.excludedCoverArt, null)
                .build();
            init();

            MediaFileRecord mediaFileRecord = createMediaFile(MediaFileRecordDao.VERSION);
            mediaFileRecord.setPathString(dir.toString());
            try {
                mediaFileRecord.setChanged(Files.getLastModifiedTime(dir).toInstant());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            mediaFileRecord.setLastScanned(FAR_PAST);
            Mockito
                .when(mediaFileRecordDao.getMediaFile(mediaFileRecord.getPathString()))
                .thenReturn(mediaFileRecord);
            Mockito
                .when(mediaFileRecordDao.updateMediaFile(mediaFileRecord))
                .thenReturn(Optional.of(mediaFileRecord));

            assertEquals(mediaFileRecord.getChanged(),
                    Files.getLastModifiedTime(mediaFileRecord.toPath()).toInstant());
            assertEquals(FAR_PAST, mediaFileRecord.getLastScanned());
            assertEquals(mediaFileRecord,
                    mediaFileRecordStore.checkLastModified(scanStart, mediaFileRecord).get());
            Mockito
                .verify(mediaFileRecordDao, Mockito.times(1))
                .updateMediaFile(Mockito.any(MediaFileRecord.class));
            Mockito.clearInvocations(mediaFileRecordDao);

            try {
                mediaFileRecord
                    .setChanged(
                            Files.getLastModifiedTime(dir).toInstant().plus(1, ChronoUnit.DAYS));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            assertThat("Changed Gt LastModified", mediaFileRecord.getChanged().toEpochMilli(),
                    greaterThan(Files.getLastModifiedTime(mediaFileRecord.toPath()).toMillis()));
            assertEquals(FAR_PAST, mediaFileRecord.getLastScanned());
            assertEquals(mediaFileRecord,
                    mediaFileRecordStore.checkLastModified(scanStart, mediaFileRecord).get());
            Mockito
                .verify(mediaFileRecordDao, Mockito.times(1))
                .updateMediaFile(Mockito.any(MediaFileRecord.class));
        }

        @CheckLastModifiedDecision.Conditions.MediaFile.Version.GtEqDaoVersion
        @CheckLastModifiedDecision.Conditions.IgnoreFileTimestamps.True
        @CheckLastModifiedDecision.Conditions.MediaFile.Changed.GtEqLastModified
        @CheckLastModifiedDecision.Conditions.MediaFile.LastScanned.NeZeroDate
        @CheckLastModifiedDecision.Result.CreateOrUpdate.False
        @Test
        void c04() throws ExecutionException, IOException {
            settingsFacade = SettingsFacadeBuilder
                .create()
                .withBoolean(SKeys.musicFolder.scan.ignoreFileTimestamps, true)
                .withString(SKeys.general.index.indexString, INDEX_STRING)
                .withString(SKeys.general.extension.videoFileTypes, null)
                .withString(SKeys.general.extension.musicFileTypes, "mp3")
                .withString(SKeys.general.extension.excludedCoverArt, null)
                .build();
            init();

            MediaFileRecord mediaFileRecord = createMediaFile(MediaFileRecordDao.VERSION);
            mediaFileRecord.setPathString(dir.toString());
            try {
                mediaFileRecord.setChanged(Files.getLastModifiedTime(dir).toInstant());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            mediaFileRecord.setLastScanned(mediaFileRecord.getChanged().plus(1, ChronoUnit.DAYS));

            assertEquals(mediaFileRecord.getChanged(),
                    Files.getLastModifiedTime(mediaFileRecord.toPath()).toInstant());
            assertNotEquals(FAR_PAST, mediaFileRecord.getLastScanned());
            assertTrue(
                    mediaFileRecordStore.checkLastModified(scanStart, mediaFileRecord).isEmpty());
            Mockito
                .verify(mediaFileRecordDao, Mockito.never())
                .updateMediaFile(Mockito.any(MediaFileRecord.class));

            try {
                mediaFileRecord
                    .setChanged(
                            Files.getLastModifiedTime(dir).toInstant().plus(1, ChronoUnit.DAYS));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            assertThat("Changed Gt LastModified", mediaFileRecord.getChanged().toEpochMilli(),
                    greaterThan(Files.getLastModifiedTime(mediaFileRecord.toPath()).toMillis()));
            assertNotEquals(FAR_PAST, mediaFileRecord.getLastScanned());
            assertTrue(
                    mediaFileRecordStore.checkLastModified(scanStart, mediaFileRecord).isEmpty());
            Mockito
                .verify(mediaFileRecordDao, Mockito.never())
                .updateMediaFile(Mockito.any(MediaFileRecord.class));
        }

        @CheckLastModifiedDecision.Conditions.MediaFile.Version.GtEqDaoVersion
        @CheckLastModifiedDecision.Conditions.IgnoreFileTimestamps.True
        @CheckLastModifiedDecision.Conditions.MediaFile.Changed.LtLastModified
        @CheckLastModifiedDecision.Conditions.MediaFile.LastScanned.EqZeroDate
        @CheckLastModifiedDecision.Result.CreateOrUpdate.True
        @Test
        void c05() throws ExecutionException, IOException {
            settingsFacade = SettingsFacadeBuilder
                .create()
                .withBoolean(SKeys.musicFolder.scan.ignoreFileTimestamps, true)
                .withString(SKeys.general.index.indexString, INDEX_STRING)
                .withString(SKeys.general.extension.videoFileTypes, null)
                .withString(SKeys.general.extension.musicFileTypes, "mp3")
                .withString(SKeys.general.extension.excludedCoverArt, null)
                .build();
            init();

            MediaFileRecord mediaFileRecord = createMediaFile(MediaFileRecordDao.VERSION);
            mediaFileRecord.setPathString(dir.toString());
            try {
                mediaFileRecord
                    .setChanged(
                            Files.getLastModifiedTime(dir).toInstant().minus(1, ChronoUnit.DAYS));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            mediaFileRecord.setLastScanned(FAR_PAST);
            Mockito
                .when(mediaFileRecordDao.getMediaFile(mediaFileRecord.getPathString()))
                .thenReturn(mediaFileRecord);
            Mockito
                .when(mediaFileRecordDao.updateMediaFile(mediaFileRecord))
                .thenReturn(Optional.of(mediaFileRecord));

            assertThat("Changed Lt LastModified", mediaFileRecord.getChanged().toEpochMilli(),
                    lessThan(Files.getLastModifiedTime(mediaFileRecord.toPath()).toMillis()));
            assertEquals(FAR_PAST, mediaFileRecord.getLastScanned());
            assertEquals(mediaFileRecord,
                    mediaFileRecordStore.checkLastModified(scanStart, mediaFileRecord).get());
            Mockito
                .verify(mediaFileRecordDao, Mockito.times(1))
                .updateMediaFile(Mockito.any(MediaFileRecord.class));
        }

        @CheckLastModifiedDecision.Conditions.MediaFile.Version.GtEqDaoVersion
        @CheckLastModifiedDecision.Conditions.IgnoreFileTimestamps.True
        @CheckLastModifiedDecision.Conditions.MediaFile.Changed.LtLastModified
        @CheckLastModifiedDecision.Conditions.MediaFile.LastScanned.NeZeroDate
        @CheckLastModifiedDecision.Result.CreateOrUpdate.False
        @Test
        void c06() throws ExecutionException, IOException {
            settingsFacade = SettingsFacadeBuilder
                .create()
                .withBoolean(SKeys.musicFolder.scan.ignoreFileTimestamps, true)
                .withString(SKeys.general.index.indexString, INDEX_STRING)
                .withString(SKeys.general.extension.videoFileTypes, null)
                .withString(SKeys.general.extension.musicFileTypes, "mp3")
                .withString(SKeys.general.extension.excludedCoverArt, null)
                .build();
            init();

            MediaFileRecord mediaFileRecord = createMediaFile(MediaFileRecordDao.VERSION);
            mediaFileRecord.setPathString(dir.toString());
            try {
                mediaFileRecord
                    .setChanged(
                            Files.getLastModifiedTime(dir).toInstant().minus(1, ChronoUnit.DAYS));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            mediaFileRecord.setLastScanned(mediaFileRecord.getChanged());

            assertThat("Changed Lt LastModified", mediaFileRecord.getChanged().toEpochMilli(),
                    lessThan(Files.getLastModifiedTime(mediaFileRecord.toPath()).toMillis()));
            assertNotEquals(FAR_PAST, mediaFileRecord.getLastScanned());
            assertTrue(
                    mediaFileRecordStore.checkLastModified(scanStart, mediaFileRecord).isEmpty());
            Mockito
                .verify(mediaFileRecordDao, Mockito.never())
                .updateMediaFile(Mockito.any(MediaFileRecord.class));
        }

        @CheckLastModifiedDecision.Conditions.MediaFile.Version.GtEqDaoVersion
        @CheckLastModifiedDecision.Conditions.IgnoreFileTimestamps.False
        @CheckLastModifiedDecision.Conditions.MediaFile.Changed.GtEqLastModified
        @CheckLastModifiedDecision.Conditions.MediaFile.LastScanned.EqZeroDate
        @CheckLastModifiedDecision.Result.CreateOrUpdate.True
        @Test
        void c07() throws ExecutionException, IOException {
            settingsFacade = SettingsFacadeBuilder
                .create()
                .withBoolean(SKeys.musicFolder.scan.ignoreFileTimestamps, false)
                .withString(SKeys.general.index.indexString, INDEX_STRING)
                .withString(SKeys.general.extension.videoFileTypes, null)
                .withString(SKeys.general.extension.musicFileTypes, "mp3")
                .withString(SKeys.general.extension.excludedCoverArt, null)
                .build();
            init();

            MediaFileRecord mediaFileRecord = createMediaFile(MediaFileRecordDao.VERSION);
            mediaFileRecord.setPathString(dir.toString());
            try {
                mediaFileRecord.setChanged(Files.getLastModifiedTime(dir).toInstant());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            mediaFileRecord.setLastScanned(FAR_PAST);
            Mockito
                .when(mediaFileRecordDao.getMediaFile(mediaFileRecord.getPathString()))
                .thenReturn(mediaFileRecord);
            Mockito
                .when(mediaFileRecordDao.updateMediaFile(mediaFileRecord))
                .thenReturn(Optional.of(mediaFileRecord));

            assertEquals(mediaFileRecord.getChanged().toEpochMilli(),
                    Files.getLastModifiedTime(mediaFileRecord.toPath()).toMillis());
            assertEquals(FAR_PAST, mediaFileRecord.getLastScanned());
            assertEquals(mediaFileRecord,
                    mediaFileRecordStore.checkLastModified(scanStart, mediaFileRecord).get());
            Mockito
                .verify(mediaFileRecordDao, Mockito.times(1))
                .updateMediaFile(Mockito.any(MediaFileRecord.class));
            Mockito.clearInvocations(mediaFileRecordDao);

            try {
                mediaFileRecord
                    .setChanged(
                            Files.getLastModifiedTime(dir).toInstant().plus(1, ChronoUnit.DAYS));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            assertThat("Changed Gt LastModified", mediaFileRecord.getChanged().toEpochMilli(),
                    greaterThan(Files.getLastModifiedTime(mediaFileRecord.toPath()).toMillis()));
            assertEquals(FAR_PAST, mediaFileRecord.getLastScanned());
            assertEquals(mediaFileRecord,
                    mediaFileRecordStore.checkLastModified(scanStart, mediaFileRecord).get());
            Mockito
                .verify(mediaFileRecordDao, Mockito.times(1))
                .updateMediaFile(Mockito.any(MediaFileRecord.class));
        }

        @CheckLastModifiedDecision.Conditions.MediaFile.Version.GtEqDaoVersion
        @CheckLastModifiedDecision.Conditions.IgnoreFileTimestamps.False
        @CheckLastModifiedDecision.Conditions.MediaFile.Changed.GtEqLastModified
        @CheckLastModifiedDecision.Conditions.MediaFile.LastScanned.NeZeroDate
        @CheckLastModifiedDecision.Result.CreateOrUpdate.False
        @Test
        void c08() throws ExecutionException, IOException {
            settingsFacade = SettingsFacadeBuilder
                .create()
                .withBoolean(SKeys.musicFolder.scan.ignoreFileTimestamps, false)
                .withString(SKeys.general.index.indexString, INDEX_STRING)
                .withString(SKeys.general.extension.videoFileTypes, null)
                .withString(SKeys.general.extension.musicFileTypes, "mp3")
                .withString(SKeys.general.extension.excludedCoverArt, null)
                .build();
            init();

            MediaFileRecord mediaFileRecord = createMediaFile(MediaFileRecordDao.VERSION);
            mediaFileRecord.setPathString(dir.toString());
            try {
                mediaFileRecord
                    .setChanged(Files
                        .getLastModifiedTime(dir)
                        .toInstant()
                        .truncatedTo(ChronoUnit.MILLIS));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            mediaFileRecord.setLastScanned(mediaFileRecord.getChanged());

            assertEquals(mediaFileRecord.getChanged().toEpochMilli(),
                    Files.getLastModifiedTime(mediaFileRecord.toPath()).toMillis());
            assertNotEquals(FAR_PAST, mediaFileRecord.getLastScanned());
            assertTrue(
                    mediaFileRecordStore.checkLastModified(scanStart, mediaFileRecord).isEmpty());
            Mockito
                .verify(mediaFileRecordDao, Mockito.never())
                .updateMediaFile(Mockito.any(MediaFileRecord.class));

            try {
                mediaFileRecord
                    .setChanged(Files
                        .getLastModifiedTime(dir)
                        .toInstant()
                        .plus(1, ChronoUnit.DAYS)
                        .truncatedTo(ChronoUnit.MILLIS));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            assertThat("Changed Gt LastModified", mediaFileRecord.getChanged().toEpochMilli(),
                    greaterThan(Files.getLastModifiedTime(mediaFileRecord.toPath()).toMillis()));
            assertNotEquals(FAR_PAST, mediaFileRecord.getLastScanned());
            assertTrue(
                    mediaFileRecordStore.checkLastModified(scanStart, mediaFileRecord).isEmpty());
            Mockito
                .verify(mediaFileRecordDao, Mockito.never())
                .updateMediaFile(Mockito.any(MediaFileRecord.class));

        }

        @CheckLastModifiedDecision.Conditions.MediaFile.Version.GtEqDaoVersion
        @CheckLastModifiedDecision.Conditions.IgnoreFileTimestamps.False
        @CheckLastModifiedDecision.Conditions.MediaFile.Changed.LtLastModified
        @CheckLastModifiedDecision.Conditions.MediaFile.LastScanned.EqZeroDate
        @CheckLastModifiedDecision.Result.CreateOrUpdate.True
        @Test
        void c09() throws ExecutionException, IOException {
            settingsFacade = SettingsFacadeBuilder
                .create()
                .withBoolean(SKeys.musicFolder.scan.ignoreFileTimestamps, true)
                .withString(SKeys.general.index.indexString, INDEX_STRING)
                .withString(SKeys.general.extension.videoFileTypes, null)
                .withString(SKeys.general.extension.musicFileTypes, "mp3")
                .withString(SKeys.general.extension.excludedCoverArt, null)
                .build();
            init();

            MediaFileRecord mediaFileRecord = createMediaFile(MediaFileRecordDao.VERSION);
            mediaFileRecord.setPathString(dir.toString());
            try {
                mediaFileRecord
                    .setChanged(
                            Files.getLastModifiedTime(dir).toInstant().minus(1, ChronoUnit.DAYS));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            mediaFileRecord.setLastScanned(FAR_PAST);
            Mockito
                .when(mediaFileRecordDao.getMediaFile(mediaFileRecord.getPathString()))
                .thenReturn(mediaFileRecord);
            Mockito
                .when(mediaFileRecordDao.updateMediaFile(mediaFileRecord))
                .thenReturn(Optional.of(mediaFileRecord));

            assertThat("Changed Lt LastModified", mediaFileRecord.getChanged().toEpochMilli(),
                    lessThan(Files.getLastModifiedTime(mediaFileRecord.toPath()).toMillis()));
            assertEquals(FAR_PAST, mediaFileRecord.getLastScanned());
            assertEquals(mediaFileRecord,
                    mediaFileRecordStore.checkLastModified(scanStart, mediaFileRecord).get());
            Mockito
                .verify(mediaFileRecordDao, Mockito.times(1))
                .updateMediaFile(Mockito.any(MediaFileRecord.class));
        }

        @CheckLastModifiedDecision.Conditions.MediaFile.Version.GtEqDaoVersion
        @CheckLastModifiedDecision.Conditions.IgnoreFileTimestamps.False
        @CheckLastModifiedDecision.Conditions.MediaFile.Changed.LtLastModified
        @CheckLastModifiedDecision.Conditions.MediaFile.LastScanned.NeZeroDate
        @CheckLastModifiedDecision.Result.CreateOrUpdate.True
        @Test
        void c10() throws ExecutionException, IOException {
            settingsFacade = SettingsFacadeBuilder
                .create()
                .withBoolean(SKeys.musicFolder.scan.ignoreFileTimestamps, false)
                .withString(SKeys.general.index.indexString, INDEX_STRING)
                .withString(SKeys.general.extension.videoFileTypes, null)
                .withString(SKeys.general.extension.musicFileTypes, "mp3")
                .withString(SKeys.general.extension.excludedCoverArt, null)
                .build();
            init();

            MediaFileRecord mediaFileRecord = createMediaFile(MediaFileRecordDao.VERSION);
            mediaFileRecord.setPathString(dir.toString());
            try {
                mediaFileRecord
                    .setChanged(
                            Files.getLastModifiedTime(dir).toInstant().minus(1, ChronoUnit.DAYS));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            mediaFileRecord.setLastScanned(mediaFileRecord.getChanged());
            Mockito
                .when(mediaFileRecordDao.getMediaFile(mediaFileRecord.getPathString()))
                .thenReturn(mediaFileRecord);
            Mockito
                .when(mediaFileRecordDao.updateMediaFile(mediaFileRecord))
                .thenReturn(Optional.of(mediaFileRecord));

            assertThat("Changed Lt LastModified", mediaFileRecord.getChanged().toEpochMilli(),
                    lessThan(Files.getLastModifiedTime(mediaFileRecord.toPath()).toMillis()));
            assertNotEquals(FAR_PAST, mediaFileRecord.getLastScanned());
            assertEquals(mediaFileRecord,
                    mediaFileRecordStore.checkLastModified(scanStart, mediaFileRecord).get());
            Mockito
                .verify(mediaFileRecordDao, Mockito.times(1))
                .updateMediaFile(Mockito.any(MediaFileRecord.class));
        }
    }

    @Nested
    class CreateMediaFileTest {

        @Test
        void testCreateMediaFile() throws URISyntaxException, IOException {
            Path path = createPath("/MEDIAS/Music2/_DIR_ chrome hoof - 2004/10 telegraph hill.mp3");
            assertFalse(Files.isDirectory(path));

            Instant scanStart = databaseTime.now();

            ArgumentCaptor<MediaFileRecord> mediaFileRecordCaptor = ArgumentCaptor
                .forClass(MediaFileRecord.class);
            Mockito
                .when(mediaFileRecordDao.createMediaFile(mediaFileRecordCaptor.capture()))
                .thenReturn(new MediaFileRecord());

            mediaFileRecordStore.createMediaFile(scanStart, path);

            Mockito
                .verify(mediaFileRecordDao, Mockito.times(1))
                .createMediaFile(Mockito.any(MediaFileRecord.class));
            MediaFileRecord mediaFileRecord = mediaFileRecordCaptor.getValue();

            assertEquals(Files.getLastModifiedTime(mediaFileRecord.toPath()).toMillis(),
                    mediaFileRecord.getChanged().toEpochMilli());
            assertEquals(Files.getLastModifiedTime(mediaFileRecord.toPath()).toMillis(),
                    mediaFileRecord.getCreated().toEpochMilli());
            assertEquals(scanStart.toEpochMilli(), mediaFileRecord.getLastScanned().toEpochMilli());
            assertEquals(FAR_PAST.toEpochMilli(),
                    mediaFileRecord.getChildrenLastUpdated().toEpochMilli());
            assertEquals(0, mediaFileRecord.getPlayCount());
            assertNull(mediaFileRecord.getLastPlayed());
            assertNull(mediaFileRecord.getComment());

            // Update case
            mediaFileRecord.setPlayCount(100);
            Instant lastPlayed = now();
            mediaFileRecord.setLastPlayed(lastPlayed);
            mediaFileRecord.setComment("comment");
            Mockito
                .when(mediaFileRecordDao.getMediaFile(mediaFileRecord.getPathString()))
                .thenReturn(mediaFileRecord);

            Mockito.clearInvocations(mediaFileRecordDao);
            mediaFileRecordCaptor = ArgumentCaptor.forClass(MediaFileRecord.class);
            Mockito
                .when(mediaFileRecordDao.updateMediaFile(mediaFileRecordCaptor.capture()))
                .thenReturn(Optional.empty());

            Instant statsUpdated = now();
            mediaFileRecordStore.refreshMediaFile(statsUpdated, mediaFileRecord);
            Mockito
                .verify(mediaFileRecordDao, Mockito.times(1))
                .updateMediaFile(Mockito.any(MediaFileRecord.class));
            mediaFileRecord = mediaFileRecordCaptor.getValue();

            assertEquals(Files.getLastModifiedTime(mediaFileRecord.toPath()).toMillis(),
                    mediaFileRecord.getChanged().toEpochMilli());
            assertEquals(Files.getLastModifiedTime(mediaFileRecord.toPath()).toMillis(),
                    mediaFileRecord.getCreated().toEpochMilli());
            assertEquals(statsUpdated, mediaFileRecord.getLastScanned());
            assertEquals(FAR_PAST, mediaFileRecord.getChildrenLastUpdated());
            assertEquals(100, mediaFileRecord.getPlayCount());
            assertEquals(lastPlayed.toEpochMilli(), mediaFileRecord.getLastPlayed().toEpochMilli());
            assertEquals("comment", mediaFileRecord.getComment());
        }

        @Test
        void testApplyFile() throws URISyntaxException {

            final Instant scanStart = now();

            // Newly created case
            ArgumentCaptor<MediaFileRecord> mfCaptor = ArgumentCaptor
                .forClass(MediaFileRecord.class);
            Mockito.doReturn(null).when(mediaFileRecordDao).createMediaFile(mfCaptor.capture());

            Path path = createPath("/MEDIAS/Music2/_DIR_ chrome hoof - 2004/10 telegraph hill.mp3");
            assertFalse(Files.isDirectory(path));
            mediaFileRecordStore.createMediaFile(databaseTime.now(), path);
            MediaFileRecord mediaFileRecord = mfCaptor.getValue();

            assertThat("Because the parsed time is recorded.",
                    mediaFileRecord.getLastScanned().toEpochMilli(),
                    greaterThanOrEqualTo(scanStart.toEpochMilli()));
            assertEquals(FAR_PAST.toEpochMilli(),
                    mediaFileRecord.getChildrenLastUpdated().toEpochMilli());

            // Update case
            Mockito
                .when(mediaFileRecordDao.createMediaFile(mediaFileRecord))
                .thenReturn(mediaFileRecord);
            mediaFileRecord = mediaFileRecordStore.createMediaFile(now(), path).get();
            assertThat("Because the parsed time is set.",
                    mediaFileRecord.getLastScanned().toEpochMilli(),
                    greaterThanOrEqualTo(scanStart.toEpochMilli()));
            assertEquals(FAR_PAST.toEpochMilli(),
                    mediaFileRecord.getChildrenLastUpdated().toEpochMilli());
        }

        @Test
        void testApplyDirWithoutChild() throws URISyntaxException {

            String indexStr = "A B C D E F G H I J K L M N O P Q R S T U V W X-Z(XYZ)";
            settingsFacade = SettingsFacadeBuilder
                .create()
                .withBoolean(SKeys.musicFolder.scan.ignoreFileTimestamps, true)
                .withString(SKeys.general.index.indexString, indexStr)
                .withString(SKeys.general.extension.videoFileTypes, null)
                .withString(SKeys.general.extension.musicFileTypes, "mp3")
                .withString(SKeys.general.extension.excludedCoverArt, null)
                .build();
            init();

            Path path = createPath("/MEDIAS/Music2");
            assertTrue(Files.isDirectory(path));
            final Instant scanStart = now();

            // Newly created case
            ArgumentCaptor<MediaFileRecord> mfCaptor = ArgumentCaptor
                .forClass(MediaFileRecord.class);
            Mockito.doReturn(null).when(mediaFileRecordDao).createMediaFile(mfCaptor.capture());
            mediaFileRecordStore.createMediaFile(scanStart, path);
            MediaFileRecord mediaFileRecord = mfCaptor.getValue();
            assertThat("Because the parsed time is set.", scanStart.toEpochMilli(),
                    greaterThanOrEqualTo(mediaFileRecord.getLastScanned().toEpochMilli()));
            assertEquals(FAR_PAST.toEpochMilli(),
                    mediaFileRecord.getChildrenLastUpdated().toEpochMilli());

            // Update case
            Mockito
                .when(mediaFileRecordDao.getMediaFile(path.toString()))
                .thenReturn(mediaFileRecord);
            Mockito.doReturn(null).when(mediaFileRecordDao).createMediaFile(mfCaptor.capture());
            mediaFileRecordStore.createMediaFile(scanStart, path);
            mediaFileRecord = mfCaptor.getValue();
            assertThat("Because the parsed time is set.", scanStart.toEpochMilli(),
                    greaterThanOrEqualTo(mediaFileRecord.getLastScanned().toEpochMilli()));
            assertEquals(FAR_PAST.toEpochMilli(),
                    mediaFileRecord.getChildrenLastUpdated().toEpochMilli());
        }

        @Test
        void testApplyDirWithChild() throws URISyntaxException {
            MusicParser musicParser = mock(MusicParser.class);
            Mockito
                .when(musicParser.getMetaData(Mockito.any(Path.class)))
                .thenReturn(new MetaData());
            Mockito
                .when(libraryAccessPolicy.isInMediaLibrary(Mockito.any(Path.class)))
                .thenReturn(true);

            Path dir = createPath("/MEDIAS/Music2/_DIR_ chrome hoof - 2004");
            assertTrue(Files.isDirectory(dir));

            Instant scanStart = now();

            final ArgumentCaptor<String> pathsCaptor = ArgumentCaptor.forClass(String.class);
            final ArgumentCaptor<MediaFileRecord> mediaFileRecordCaptor = ArgumentCaptor
                .forClass(MediaFileRecord.class);

            mediaFileRecordStore.createMediaFile(scanStart, dir);

            // Because firstChild is NOT parsed(v111.6.0)
            Mockito.verify(musicParser, Mockito.never()).getMetaData(Mockito.any(Path.class));

            /*
             * Because firstChild is registered. Since firstChild is registered at this
             * time, firstChild will not be parsed when updateChildren is executed.
             */
            Mockito
                .verify(mediaFileRecordDao, Mockito.times(1))
                .createMediaFile(mediaFileRecordCaptor.capture());
            // [Windows] assertEquals("02 eyes like dull hazlenuts",
            // mediaFileCaptor.getValue().getName());
            // [Linux] assertEquals("10 telegraph hill",
            // mediaFileCaptor.getValue().getName());

            // never(v111.6.0)
            Mockito.verify(mediaFileRecordDao, Mockito.never()).getMediaFile(pathsCaptor.capture());
        }
    }

    @Test
    void testGetGenresString() {
        List<String> genres = Collections.emptyList();
        Mockito
            .when(mediaFileRecordDao.getID3AlbumGenres(Mockito.any(MediaFileRecord.class)))
            .thenReturn(genres);
        MediaFileRecord album = new MediaFileRecord();
        assertNull(mediaFileRecordStore.getID3AlbumGenresString(album));

        genres = List.of("GenreA");
        Mockito
            .when(mediaFileRecordDao.getID3AlbumGenres(Mockito.any(MediaFileRecord.class)))
            .thenReturn(genres);
        assertEquals("GenreA", mediaFileRecordStore.getID3AlbumGenresString(album));

        genres = List.of("GenreA", "GenreB");
        Mockito
            .when(mediaFileRecordDao.getID3AlbumGenres(Mockito.any(MediaFileRecord.class)))
            .thenReturn(genres);
        assertEquals("GenreA;GenreB", mediaFileRecordStore.getID3AlbumGenresString(album));

        genres = List.of("GenreA", "GenreA;GenreB");
        Mockito
            .when(mediaFileRecordDao.getID3AlbumGenres(Mockito.any(MediaFileRecord.class)))
            .thenReturn(genres);
        assertEquals("GenreA;GenreA;GenreB", mediaFileRecordStore.getID3AlbumGenresString(album));
    }

    @Nested
    class FindCoverArtTest {

        private Path createPath(String path) throws URISyntaxException {
            return Path.of(MediaFileRecordStoreTest.class.getResource(path).toURI());
        }

        @Test
        void coverArtFileTypesTest() throws ExecutionException, URISyntaxException {
            // fileNames
            Path path = createPath("/MEDIAS/Metadata/coverart/cover.jpg");
            assertEquals(path.toString(), mediaFileRecordStore.findCoverArt(path).get().toString());
            path = createPath("/MEDIAS/Metadata/coverart/cover.png");
            assertEquals(path.toString(), mediaFileRecordStore.findCoverArt(path).get().toString());
            path = createPath("/MEDIAS/Metadata/coverart/cover.gif");
            assertEquals(path.toString(), mediaFileRecordStore.findCoverArt(path).get().toString());
            path = createPath("/MEDIAS/Metadata/coverart/folder.gif");
            assertEquals(path.toString(), mediaFileRecordStore.findCoverArt(path).get().toString());

            // extensions
            path = createPath("/MEDIAS/Metadata/coverart/album.gif");
            assertEquals(path.toString(), mediaFileRecordStore.findCoverArt(path).get().toString());
            path = createPath("/MEDIAS/Metadata/coverart/album.jpeg");
            assertEquals(path.toString(), mediaFileRecordStore.findCoverArt(path).get().toString());
            path = createPath("/MEDIAS/Metadata/coverart/album.gif");
            assertEquals(path.toString(), mediaFileRecordStore.findCoverArt(path).get().toString());
            path = createPath("/MEDIAS/Metadata/coverart/album.png");
            assertEquals(path.toString(), mediaFileRecordStore.findCoverArt(path).get().toString());

            // letter case
            path = createPath("/MEDIAS/Metadata/coverart/coveratrt.GIF");
            assertEquals(path.toString(), mediaFileRecordStore.findCoverArt(path).get().toString());

            // dir
            path = createPath("/MEDIAS/Metadata/coverart/coveratrt.jpg");
            assertTrue(Files.exists(path));
            assertTrue(mediaFileRecordStore.findCoverArt(path).isEmpty());

            // Exclude specific cover art (like caches WMP makes without permission)
            path = createPath("/MEDIAS/Metadata/coverart/exclude");
            assertTrue(Files.exists(path));
            assertTrue(mediaFileRecordStore.findCoverArt(path).isEmpty());
        }

        @Test
        @DisabledOnOs(OS.LINUX)
        void testIsEmbeddedArtworkApplicableOnWin() throws ExecutionException, URISyntaxException {

            Mockito
                .when(libraryAccessPolicy.isInMediaLibrary(Mockito.any(Path.class)))
                .thenReturn(true);

            // coverArt(Since it depends on NIO, it is OS dependent. That's the
            // specification.)
            Path parent = createPath("/MEDIAS/Metadata/coverart");
            Path firstChild = createPath("/MEDIAS/Metadata/coverart/album.gif");
            assertEquals(firstChild, mediaFileRecordStore.findCoverArt(parent).get());

            // coverArt
            Path containsEmbeddedFormats = createPath("/MEDIAS/Metadata/v2.4");
            Path embeddedFormat = createPath("/MEDIAS/Metadata/v2.4/Mp3tag2.9.7.mp3");
            assertEquals(embeddedFormat,
                    mediaFileRecordStore.findCoverArt(containsEmbeddedFormats).get());

            // empty
            Path containsDirOnly = createPath("/MEDIAS/Metadata/tagger3");
            assertTrue(mediaFileRecordStore.findCoverArt(containsDirOnly).isEmpty());
        }
    }
}
