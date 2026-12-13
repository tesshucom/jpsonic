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
 * (C) 2026 tesshucom
 */

package com.tesshu.jpsonic.infrastructure.scanner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;

import com.tesshu.jpsonic.MusicFolderTestDataUtils;
import com.tesshu.jpsonic.domain.model.MediaFile;
import com.tesshu.jpsonic.domain.model.MusicFolder;
import com.tesshu.jpsonic.domain.provider.resource.MediaFileProvider;
import com.tesshu.jpsonic.domain.provider.resource.MusicFolderProvider;
import com.tesshu.jpsonic.infrastructure.db.DatabaseTime;
import com.tesshu.jpsonic.persistence.NeedsDB;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@ActiveProfiles("test")
@SpringBootTest
@NeedsDB
public class MusicFolderProviderTest extends AbstractNeedsScan {

    private static final String USERNAME_GUEST = "guest";
    
    @Autowired
    private MusicFolderProvider musicFolderProvider;
    @Autowired
    private MusicFolderRegistrarImpl musicFolderRegistrar;
    @Autowired
    private MediaFileProvider mediaFileProvider;
    @Autowired
    private DatabaseTime databaseTime;

    public List<MusicFolder> getMusicFolders() {
        return MusicFolderTestDataUtils.getTestMusicFolders();
    }    

    @BeforeEach
    void setup() {
        if(!isDataBasePopulated()) {
            musicFolderProvider
            .findAllMusicFolders()
            .stream()
            .map(MusicFolder::id)
            .forEach(id -> musicFolderRegistrar.delete(databaseTime.now(), id));
        }
        populateDatabaseOnlyOnce();
    }

    @Test
    public void testfindGuestFolders() {
        List<MusicFolder> folderEntities = musicFolderProvider
            .findAllMusicFolders();
        assertEquals(2, folderEntities.size());

        folderEntities = musicFolderProvider
            .findMusicFoldersForUser(USERNAME_GUEST);
        assertEquals(2, folderEntities.size());
        List<MusicFolder> folders = musicFolderProvider.findGuestFolders();
        assertEquals(2, folders.size());

        // cashed
        folders = musicFolderProvider.findGuestFolders();
        assertEquals(2, folders.size());

        MusicFolder folder = folderEntities
            .stream()
            .filter(f -> "Music".equals(f.name()))
            .findFirst()
            .get();
        MusicFolder folder2 = folderEntities
            .stream()
            .filter(f -> "Music2".equals(f.name()))
            .findFirst()
            .get();

        musicFolderRegistrar
            .setMusicFoldersForUser(USERNAME_GUEST, List.of(folder.id()));

        folderEntities = musicFolderProvider
            .findMusicFoldersForUser(USERNAME_GUEST);
        assertEquals(1, folderEntities.size());
        folders = musicFolderProvider.findGuestFolders();
        assertEquals(1, folders.size());

        musicFolderRegistrar
            .setMusicFoldersForUser(USERNAME_GUEST,
                    List.of(folder.id(), folder2.id()));

        folderEntities = musicFolderProvider
            .findMusicFoldersForUser(USERNAME_GUEST);
        assertEquals(2, folderEntities.size());
        folders = musicFolderProvider.findGuestFolders();
        assertEquals(2, folders.size());

        musicFolderRegistrar.updateEnabled(databaseTime.now(), folder2.id(), false);

        folderEntities = musicFolderProvider
            .findMusicFoldersForUser(USERNAME_GUEST);
        assertEquals(1, folderEntities.size());
        folders = musicFolderProvider.findGuestFolders();
        assertEquals(1, folders.size());

        musicFolderRegistrar.updateEnabled(databaseTime.now(), folder2.id(), true);

        folderEntities = musicFolderProvider
            .findMusicFoldersForUser(USERNAME_GUEST);
        assertEquals(2, folderEntities.size());
        folders = musicFolderProvider.findGuestFolders();
        assertEquals(2, folders.size());
    }
    

    @Test
    public void testRequireMusicFolder() {
        List<MusicFolder> folders = musicFolderProvider.findGuestFolders();
        assertEquals(2, folders.size());
        MusicFolder folder = folders
            .stream()
            .filter(f -> "Music".equals(f.name()))
            .findFirst()
            .get();
        assertEquals(folder, musicFolderProvider.requireMusicFolder(folder.id()));

        MediaFile mediaFile = mediaFileProvider.requireMediaFile(folder);
        assertEquals(MediaFile.Type.DIRECTORY, mediaFile.type());
        assertEquals("Music", mediaFile.name());
        assertTrue(mediaFile.parentId().isEmpty());
    }
}
