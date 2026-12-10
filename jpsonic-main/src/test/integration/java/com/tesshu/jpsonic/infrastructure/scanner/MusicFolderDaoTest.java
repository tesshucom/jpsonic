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

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;

import com.tesshu.jpsonic.domain.model.MusicFolder;
import com.tesshu.jpsonic.infrastructure.db.DatabaseTime;
import com.tesshu.jpsonic.persistence.NeedsDB;
import com.tesshu.jpsonic.persistence.base.GenericDaoHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@ActiveProfiles("test")
@SpringBootTest
@NeedsDB
@SuppressWarnings("PMD.AvoidDuplicateLiterals")
class MusicFolderDaoTest {

    @Autowired
    private MusicFolderDao musicFolderDao;
    @Autowired
    private GenericDaoHelper daoHelper;
    @Autowired
    private DatabaseTime databaseTime;

    @BeforeEach
    void setup() {
        daoHelper.getJdbcTemplate().execute("delete from music_folder");
    }

    @Test
    void testCD() {
        assertEquals(0, musicFolderDao.findAllMusicFolders().size());
        Instant changed = databaseTime.now();
        musicFolderDao.createMusicFolder("path", "name", true, changed, false);
        assertEquals(1, musicFolderDao.findAllMusicFolders().size());
        MusicFolder newMusicFolder = musicFolderDao.findAllMusicFolders().get(0);
        assertEquals("path", newMusicFolder.pathString());
        assertEquals("name", newMusicFolder.name());
        assertEquals(changed, newMusicFolder.changed());
        assertTrue(newMusicFolder.enabled());
        assertFalse(newMusicFolder.archived());
        musicFolderDao.deleteMusicFolder(newMusicFolder.id());
        assertEquals(0, musicFolderDao.findAllMusicFolders().size());
    }

    @Test
    void testUpdateEnabled() {
        assertEquals(0, musicFolderDao.findAllMusicFolders().size());
        Instant changed = databaseTime.now();
        musicFolderDao.createMusicFolder("path", "name", true, changed, false);
        assertEquals(1, musicFolderDao.findAllMusicFolders().size());
        MusicFolder newMusicFolder = musicFolderDao.findAllMusicFolders().get(0);
        assertTrue(newMusicFolder.enabled());

        musicFolderDao.updateEnabled(changed, newMusicFolder.id(), false);
        newMusicFolder = musicFolderDao.findAllMusicFolders().get(0);
        assertFalse(newMusicFolder.enabled());

        musicFolderDao.deleteMusicFolder(newMusicFolder.id());
        assertEquals(0, musicFolderDao.findAllMusicFolders().size());
    }

    @Test
    void testUpdateOrder() {
        assertEquals(0, musicFolderDao.findAllMusicFolders().size());
        Instant changed = databaseTime.now();
        musicFolderDao.createMusicFolder("path", "name", true, changed, false);
        assertEquals(1, musicFolderDao.findAllMusicFolders().size());
        MusicFolder newMusicFolder = musicFolderDao.findAllMusicFolders().get(0);
        assertEquals(1, newMusicFolder.folderOrder());

        musicFolderDao.updateOrder(changed, newMusicFolder.id(), 2);
        newMusicFolder = musicFolderDao.findAllMusicFolders().get(0);
        assertEquals(2, newMusicFolder.folderOrder());

        musicFolderDao.deleteMusicFolder(newMusicFolder.id());
        assertEquals(0, musicFolderDao.findAllMusicFolders().size());
    }

    @Test
    void testUpdate() {
        assertEquals(0, musicFolderDao.findAllMusicFolders().size());
        Instant start = databaseTime.now();
        musicFolderDao.createMusicFolder("path", "name", true, start, false);
        assertEquals(1, musicFolderDao.findAllMusicFolders().size());
        MusicFolder newMusicFolder = musicFolderDao.findAllMusicFolders().get(0);
        assertEquals(start, newMusicFolder.changed());

        Instant changed = databaseTime.now();
        musicFolderDao
            .updateMusicFolder(newMusicFolder.id(), "path1", "name1", false, changed, true);
        newMusicFolder = musicFolderDao.findAllMusicFolders().get(0);
        assertEquals("path1", newMusicFolder.pathString());
        assertEquals("name1", newMusicFolder.name());
        assertEquals(changed, newMusicFolder.changed());
        assertFalse(newMusicFolder.enabled());
        assertTrue(newMusicFolder.archived());
        musicFolderDao.deleteMusicFolder(newMusicFolder.id());
        assertEquals(0, musicFolderDao.findAllMusicFolders().size());
    }

}
