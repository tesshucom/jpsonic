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
 * (C) 2023 tesshucom
 */

package com.tesshu.jpsonic.infrastructure.scanner;

import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.annotation.Documented;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.stream.Collectors;

import com.tesshu.jpsonic.domain.event.lifecycle.MusicFolderChangedEvent;
import com.tesshu.jpsonic.domain.model.MusicFolder;
import com.tesshu.jpsonic.infrastructure.db.DatabaseTimeTestUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

@SuppressWarnings("PMD.AvoidDuplicateLiterals")
@SpringJUnitConfig(MusicFolderServiceTest.MusicFolderTestConfiguration.class)
class MusicFolderServiceTest {

    @Autowired
    private MusicFolderDao musicFolderDao;
    @Autowired
    private MusicFolderProviderImpl musicFolderProvider;
    @Autowired
    private MusicFolderRegistrarImpl musicFolderRegistrar;
    @Autowired
    private ScannerStateServiceImpl scannerStateService;

    @Autowired
    private ApplicationEventPublisher publisher;

    private static final String USER_NAME = "user";

    @BeforeEach
    void setup() throws ExecutionException, URISyntaxException {
        when(scannerStateService.tryScanningLock()).thenReturn(true);

        MusicFolder m1 = new MusicFolder(1, "/dummy/path", "Disabled&NonExisting", false, null, 0,
                false);
        MusicFolder m2 = new MusicFolder(2, "/dummy/path", "Enabled&NonExisting", true, null, 1,
                false);
        Path existingPath1 = Path
            .of(MusicFolderServiceTest.class.getResource("/MEDIAS/Music").toURI());
        assertTrue(Files.exists(existingPath1));
        MusicFolder m3 = new MusicFolder(3, existingPath1.toString(), "Disabled&Existing", false,
                null, 3, false);
        Path existingPath2 = Path
            .of(MusicFolderServiceTest.class.getResource("/MEDIAS/Music2").toURI());
        assertTrue(Files.exists(existingPath2));
        MusicFolder m4 = new MusicFolder(4, existingPath2.toString(), "Enabled&Existing", true,
                null, 4, false);
        List<MusicFolder> folders = Arrays.asList(m1, m2, m3, m4);
        when(musicFolderDao.findAllMusicFolders()).thenReturn(folders);
    }

    @Documented
    private @interface FindAllMusicFoldersDecisions {
        @interface Conditions {
            @interface IncludeDisabled {
                @interface True {
                }

                @interface False {
                }
            }

            @interface IncludeNonExisting {
                @interface True {
                }

                @interface False {
                }
            }
        }
    }

    @Test
    @FindAllMusicFoldersDecisions.Conditions.IncludeDisabled.False
    @FindAllMusicFoldersDecisions.Conditions.IncludeNonExisting.True
    // Same as findAllMusicFoldersDisabledExistingTest#c03 if redundantFolderCheck =
    // false, otherwise same as c01
    void testfindAllMusicFolders() {
        // Files.exists is never called
        List<MusicFolder> folders = musicFolderProvider.findAllMusicFolders();
        assertEquals(2, folders.size());
        assertEquals("Enabled&NonExisting", folders.get(0).name());
        assertEquals("Enabled&Existing", folders.get(1).name());
    }

    @Nested
    class FindAllMusicFoldersDisabledExistingTest {

        @Test
        @FindAllMusicFoldersDecisions.Conditions.IncludeDisabled.False
        @FindAllMusicFoldersDecisions.Conditions.IncludeNonExisting.False
        // Files.exists will be called 2 times
        void c01() {
            List<MusicFolder> folders = musicFolderProvider.findAllMusicFolders(false, false);
            assertEquals(1, folders.size());
            assertEquals("Enabled&Existing", folders.get(0).name());
        }

        @Test
        @FindAllMusicFoldersDecisions.Conditions.IncludeDisabled.True
        @FindAllMusicFoldersDecisions.Conditions.IncludeNonExisting.False
        // Files.exists will be called 4 times. However this pattern is not used in the
        // implementation.
        void c02() {
            List<MusicFolder> folders = musicFolderProvider.findAllMusicFolders(true, false);
            assertEquals(2, folders.size());
            assertEquals("Disabled&Existing", folders.get(0).name());
            assertEquals("Enabled&Existing", folders.get(1).name());
        }

        @Test
        @FindAllMusicFoldersDecisions.Conditions.IncludeDisabled.False
        @FindAllMusicFoldersDecisions.Conditions.IncludeNonExisting.True
        // Files.exists is never called
        void c03() {
            List<MusicFolder> folders = musicFolderProvider.findAllMusicFolders(false, true);
            assertEquals(2, folders.size());
            assertEquals("Enabled&NonExisting", folders.get(0).name());
            assertEquals("Enabled&Existing", folders.get(1).name());
        }

        @Test
        @FindAllMusicFoldersDecisions.Conditions.IncludeDisabled.True
        @FindAllMusicFoldersDecisions.Conditions.IncludeNonExisting.True
        // Files.exists is never called
        void c04() {
            List<MusicFolder> folders = musicFolderProvider.findAllMusicFolders(true, true);
            assertEquals(4, folders.size());
            assertEquals("Disabled&NonExisting", folders.get(0).name());
            assertEquals("Enabled&NonExisting", folders.get(1).name());
            assertEquals("Disabled&Existing", folders.get(2).name());
            assertEquals("Enabled&Existing", folders.get(3).name());
        }

        @Test
        void testCached() {
            List<MusicFolder> result = musicFolderDao.findAllMusicFolders();
            Mockito.doReturn(result).when(musicFolderDao).findAllMusicFolders();
            clearInvocations(musicFolderDao);

            List<MusicFolder> folders = musicFolderProvider.findAllMusicFolders(false, false);
            assertEquals(1, folders.size());

            folders = musicFolderProvider.findAllMusicFolders(false, false);
            assertEquals(1, folders.size());
            verify(musicFolderDao, never()).findAllMusicFolders();
        }
    }

    @Nested
    @FindAllMusicFoldersDecisions.Conditions.IncludeDisabled.False
    @FindAllMusicFoldersDecisions.Conditions.IncludeNonExisting.True
    // Same as findAllMusicFoldersDisabledExistingTest#c03 if redundantFolderCheck =
    // false, otherwise same as c01
    class GetMusicFoldersForUserUsernameTest {

        @BeforeEach
        void setup() {
            List<MusicFolder> enabledExisting = musicFolderDao
                .findAllMusicFolders()
                .stream()
                .filter(m -> m.id() == 4)
                .collect(Collectors.toList());
            when(musicFolderDao.findMusicFoldersForUser(USER_NAME)).thenReturn(enabledExisting);
        }

        @Test
        // Files.exists will be called 2 times (Never called if redundantFolderCheck =
        // false)
        void testEnabledExisting() {
            List<MusicFolder> folders = musicFolderProvider.findMusicFoldersForUser(USER_NAME);
            assertEquals(1, folders.size());
            assertEquals("Enabled&Existing", folders.get(0).name());
        }

        @Test
        // Files.exists will be called 2 times (Never called if redundantFolderCheck =
        // false)
        void testCached() {
            List<MusicFolder> folders = musicFolderProvider.findMusicFoldersForUser(USER_NAME);
            assertEquals(1, folders.size());
            assertEquals("Enabled&Existing", folders.get(0).name());
            folders = musicFolderProvider.findMusicFoldersForUser(USER_NAME);
            assertEquals(1, folders.size());
            assertEquals("Enabled&Existing", folders.get(0).name());
            verify(musicFolderDao, times(1)).findMusicFoldersForUser(USER_NAME);
        }
    }

    @Nested
    @FindAllMusicFoldersDecisions.Conditions.IncludeDisabled.False
    @FindAllMusicFoldersDecisions.Conditions.IncludeNonExisting.True
    // Same as findAllMusicFoldersDisabledExistingTest#c03 if redundantFolderCheck =
    // false, otherwise same as c01
    class GetMusicFoldersForUserUsernameFolderIdTest {

        @BeforeEach
        void setup() {
            List<MusicFolder> enabledExisting = musicFolderDao
                .findAllMusicFolders()
                .stream()
                .filter(m -> m.id() == 4)
                .collect(Collectors.toList());
            when(musicFolderDao.findMusicFoldersForUser(USER_NAME)).thenReturn(enabledExisting);
        }

        @Test
        // Files.exists will be called 2 times (Never called if redundantFolderCheck =
        // false)
        void testAllowed() {
            List<MusicFolder> folders = musicFolderProvider
                .findMusicFoldersForUser(USER_NAME, null);
            assertEquals(1, folders.size());
            assertEquals("Enabled&Existing", folders.get(0).name());
        }

        @Test
        // Files.exists will be called 4 times
        void testDisabledNonExisting() {
            List<MusicFolder> folders = musicFolderProvider.findMusicFoldersForUser(USER_NAME, 1);
            assertEquals(0, folders.size());
        }

        @Test
        // Files.exists will be called 4 times (Never called if redundantFolderCheck =
        // false)
        void testEnabledNonExisting() {
            musicFolderProvider.removeCacheAll();
            List<MusicFolder> folders = musicFolderProvider
                .findMusicFoldersForUser("Dummy User", 2);
            assertEquals(0, folders.size());
        }

        @Test
        // Files.exists will be called 4 times (Never called if redundantFolderCheck =
        // false)
        void testDisabledExisting() {
            List<MusicFolder> folders = musicFolderProvider.findMusicFoldersForUser(USER_NAME, 3);
            assertEquals(0, folders.size());
        }

        @Test
        // Files.exists will be called 4 times (Never called if redundantFolderCheck =
        // false)
        void testEnabledExisting() {
            List<MusicFolder> folders = musicFolderProvider.findMusicFoldersForUser(USER_NAME, 4);
            assertEquals(1, folders.size());
            assertEquals("Enabled&Existing", folders.get(0).name());
        }
    }

    @Test
    void testSetMusicFoldersForUser() {
        int folderId = 0;
        musicFolderRegistrar.setMusicFoldersForUser(USER_NAME, Arrays.asList(folderId));
        verify(musicFolderDao, times(1)).setMusicFoldersForUser(USER_NAME, Arrays.asList(folderId));
    }

    @Nested
    @FindAllMusicFoldersDecisions.Conditions.IncludeDisabled.False
    @FindAllMusicFoldersDecisions.Conditions.IncludeNonExisting.False
    // Same as findAllMusicFoldersDisabledExistingTest#c03 if redundantFolderCheck =
    // false, otherwise same as c01
    class GetMusicFolderByIdTest {

        @Test
        // Files.exists will be called 2 times (Never called if redundantFolderCheck =
        // false)
        void testDisabledNonExisting() {
            assertTrue(musicFolderProvider.findMusicFolder(1).isEmpty());
            assertThatExceptionOfType(IllegalArgumentException.class)
                .isThrownBy(() -> musicFolderProvider.requireMusicFolder(1));
        }

        @Test
        // Files.exists will be called 2 times (Never called if redundantFolderCheck =
        // false)
        void testEnabledNonExisting() {
            MusicFolder folder = musicFolderProvider.requireMusicFolder(2);
            assertEquals("Enabled&NonExisting", folder.name());
        }

        @Test
        // Files.exists will be called 2 times (Never called if redundantFolderCheck =
        // false)
        void testDisabledExisting() {
            assertTrue(musicFolderProvider.findMusicFolder(3).isEmpty());
            assertThatExceptionOfType(IllegalArgumentException.class)
                .isThrownBy(() -> musicFolderProvider.requireMusicFolder(3));
        }

        @Test
        // Files.exists will be called 2 times (Never called if redundantFolderCheck =
        // false)
        void testEnabledExisting() {
            MusicFolder folder = musicFolderProvider.requireMusicFolder(4);
            assertEquals("Enabled&Existing", folder.name());
        }
    }

    @Test
    void testCreateMusicFolder() {
        musicFolderRegistrar.createMusicFolder(DatabaseTimeTestUtils.now(), "", "", false, false);
        verify(musicFolderDao, times(1))
            .createMusicFolder(anyString(), anyString(), anyBoolean(), nullable(Instant.class),
                    anyBoolean());
    }

    @Test
    void testDeleteMusicFolder() {
        musicFolderRegistrar.delete(DatabaseTimeTestUtils.now(), -1);
        verify(musicFolderDao, times(1)).deleteMusicFolder(nullable(Integer.class));
    }

    @Test
    void testUpdateMusicFolder() {
        musicFolderRegistrar
            .updateMusicFolder(DatabaseTimeTestUtils.now(), 1, "", "", false, false);
        verify(musicFolderDao, times(1))
            .updateMusicFolder(anyInt(), anyString(), anyString(), anyBoolean(),
                    nullable(Instant.class), anyBoolean());
    }

    @Test
    void testclearMusicFolderCache() {
        clearInvocations(musicFolderDao);
        assertEquals(2, musicFolderProvider.findAllMusicFolders().size());
        verify(musicFolderDao, times(1)).findAllMusicFolders();
        clearInvocations(musicFolderDao);

        assertEquals(2, musicFolderProvider.findAllMusicFolders().size());
        verify(musicFolderDao, never()).findAllMusicFolders();
        clearInvocations(musicFolderDao);

        musicFolderProvider.findAllMusicFolders();
        verify(musicFolderDao, never()).findAllMusicFolders();
        clearInvocations(musicFolderDao);

        publisher.publishEvent(new MusicFolderChangedEvent());

        List<MusicFolder> folders2 = musicFolderProvider.findAllMusicFolders();
        assertEquals(2, folders2.size());
        verify(musicFolderDao, times(1)).findAllMusicFolders();
    }

    static class MusicFolderTestConfiguration {

        @Bean
        @Qualifier("resourceMusicFolderDao")
        MusicFolderDao musicFolderDao() {
            return mock(MusicFolderDao.class);
        }

        @Bean
        ScanLogDao scanLogDao() {
            return mock(ScanLogDao.class);
        }

        @Bean
        ScannerStateServiceImpl scannerStateService() {
            ScannerStateServiceImpl service = mock(ScannerStateServiceImpl.class);
            when(service.tryScanningLock()).thenReturn(true);
            return service;
        }

        @Bean
        MusicFolderProviderImpl musicFolderProvider(
                @Qualifier("resourceMusicFolderDao") MusicFolderDao dao) {
            return new MusicFolderProviderImpl(dao);
        }

        @Bean
        MusicFolderRegistrarImpl musicFolderRegistrar(MusicFolderProviderImpl provider,
                @Qualifier("resourceMusicFolderDao") MusicFolderDao dao, ScanLogDao scanLogDao,
                ScannerStateServiceImpl scannerStateService, ApplicationEventPublisher publisher) {
            return new MusicFolderRegistrarImpl(provider, dao, scanLogDao, scannerStateService,
                    publisher);
        }
    }
}
