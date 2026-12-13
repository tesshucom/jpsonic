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
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

import com.tesshu.jpsonic.domain.model.ScanEvent;
import com.tesshu.jpsonic.domain.provider.resource.ServerLocaleProvider;
import com.tesshu.jpsonic.infrastructure.language.MetadataReadingProcessor;
import com.tesshu.jpsonic.infrastructure.locale.ServerLocaleManager;
import com.tesshu.jpsonic.infrastructure.settings.SKeys;
import com.tesshu.jpsonic.infrastructure.settings.SettingsFacade;
import com.tesshu.jpsonic.infrastructure.settings.SettingsFacadeBuilder;
import org.junit.Ignore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

@SuppressWarnings("PMD.AvoidDuplicateLiterals")
class ScanHelperTest {

    private SettingsFacade settingsFacade;
    private ScanHelper scanHelper;
    private ScanLogDao scanLogDao;
    private MediaFileRecordStore mediaFileRecordStore;

    @BeforeEach
    void setup() {
        settingsFacade = SettingsFacadeBuilder
            .create()
            .withBoolean(SKeys.musicFolder.scan.ignoreFileTimestamps,
                    SKeys.musicFolder.scan.ignoreFileTimestamps.defaultValue())
            .withString(SKeys.podcast.folder, SKeys.podcast.folder.defaultValue())
            .withBoolean(SKeys.advanced.sort.strict, SKeys.advanced.sort.strict.defaultValue())
            .withBoolean(SKeys.advanced.scanLog.useScanLog,
                    SKeys.advanced.scanLog.useScanLog.defaultValue())
            .withInt(SKeys.advanced.scanLog.scanLogRetention,
                    SKeys.advanced.scanLog.scanLogRetention.defaultValue())
            .withBoolean(SKeys.advanced.scanLog.useScanEvents,
                    SKeys.advanced.scanLog.useScanEvents.defaultValue())
            .withBoolean(SKeys.advanced.scanLog.measureMemory,
                    SKeys.advanced.scanLog.measureMemory.defaultValue())
            .build();
        init();
    }

    @Ignore
    void init() {
        final ScannerStateServiceImpl scannerStateService = mock(ScannerStateServiceImpl.class);
        scanLogDao = mock(ScanLogDao.class);
        final MediaFileRecordDao mediaFileRecordDao = mock(MediaFileRecordDao.class);
        final Indexer indexer = mock(Indexer.class);
        mediaFileRecordStore = mock(MediaFileRecordStore.class);
        scanHelper = new ScanHelper(scannerStateService, settingsFacade, scanLogDao,
                mediaFileRecordDao, indexer, mediaFileRecordStore);
    }

    @Test
    void testCreateScanEvent() {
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

        scanHelper.createScanEvent(context, ScanEvent.Type.SUCCESS, null);
        Mockito.verify(scanLogDao, Mockito.times(1)).createScanEvent(Mockito.any(ScanEvent.class));
        scanHelper.createScanEvent(context, ScanEvent.Type.CANCELED, null);
        Mockito.verify(scanLogDao, Mockito.times(2)).createScanEvent(Mockito.any(ScanEvent.class));
        scanHelper.createScanEvent(context, ScanEvent.Type.DESTROYED, null);
        Mockito.verify(scanLogDao, Mockito.times(3)).createScanEvent(Mockito.any(ScanEvent.class));
        Mockito.clearInvocations(scanLogDao);
        scanHelper.createScanEvent(context, ScanEvent.Type.PARSE_FILE_STRUCTURE, null);
        Mockito.verify(scanLogDao, Mockito.never()).createScanEvent(Mockito.any(ScanEvent.class));

        // Log all events if useScanEvents=true
        settingsFacade = SettingsFacadeBuilder
            .create()
            .withBoolean(SKeys.musicFolder.scan.ignoreFileTimestamps,
                    SKeys.musicFolder.scan.ignoreFileTimestamps.defaultValue())
            .withString(SKeys.podcast.folder, SKeys.podcast.folder.defaultValue())
            .withBoolean(SKeys.advanced.sort.strict, SKeys.advanced.sort.strict.defaultValue())
            .withBoolean(SKeys.advanced.scanLog.useScanLog,
                    SKeys.advanced.scanLog.useScanLog.defaultValue())
            .withInt(SKeys.advanced.scanLog.scanLogRetention,
                    SKeys.advanced.scanLog.scanLogRetention.defaultValue())
            .withBoolean(SKeys.advanced.scanLog.useScanEvents, true)
            .withBoolean(SKeys.advanced.scanLog.measureMemory,
                    SKeys.advanced.scanLog.measureMemory.defaultValue())
            .build();
        init();
        context = new ScanContext(startDate,
                settingsFacade.get(SKeys.musicFolder.scan.ignoreFileTimestamps),
                settingsFacade.get(SKeys.podcast.folder),
                settingsFacade.get(SKeys.advanced.sort.strict),
                settingsFacade.get(SKeys.advanced.scanLog.useScanLog),
                settingsFacade.get(SKeys.advanced.scanLog.scanLogRetention),
                SKeys.advanced.scanLog.scanLogRetention.defaultValue(),
                settingsFacade.get(SKeys.advanced.scanLog.useScanEvents),
                settingsFacade.get(SKeys.advanced.scanLog.measureMemory));
        Mockito.clearInvocations(scanLogDao);

        scanHelper.createScanEvent(context, ScanEvent.Type.SUCCESS, null);
        Mockito.verify(scanLogDao, Mockito.times(1)).createScanEvent(Mockito.any(ScanEvent.class));
        scanHelper.createScanEvent(context, ScanEvent.Type.CANCELED, null);
        Mockito.verify(scanLogDao, Mockito.times(2)).createScanEvent(Mockito.any(ScanEvent.class));
        scanHelper.createScanEvent(context, ScanEvent.Type.DESTROYED, null);
        Mockito.verify(scanLogDao, Mockito.times(3)).createScanEvent(Mockito.any(ScanEvent.class));
        scanHelper.createScanEvent(context, ScanEvent.Type.PARSE_FILE_STRUCTURE, null);
        Mockito.verify(scanLogDao, Mockito.times(4)).createScanEvent(Mockito.any(ScanEvent.class));

        // No memory metering
        settingsFacade = SettingsFacadeBuilder
            .create()
            .withBoolean(SKeys.musicFolder.scan.ignoreFileTimestamps,
                    SKeys.musicFolder.scan.ignoreFileTimestamps.defaultValue())
            .withString(SKeys.podcast.folder, SKeys.podcast.folder.defaultValue())
            .withBoolean(SKeys.advanced.sort.strict, SKeys.advanced.sort.strict.defaultValue())
            .withBoolean(SKeys.advanced.scanLog.useScanLog,
                    SKeys.advanced.scanLog.useScanLog.defaultValue())
            .withInt(SKeys.advanced.scanLog.scanLogRetention,
                    SKeys.advanced.scanLog.scanLogRetention.defaultValue())
            .withBoolean(SKeys.advanced.scanLog.useScanEvents, true)
            .withBoolean(SKeys.advanced.scanLog.measureMemory, false)
            .build();
        init();
        context = new ScanContext(startDate,
                settingsFacade.get(SKeys.musicFolder.scan.ignoreFileTimestamps),
                settingsFacade.get(SKeys.podcast.folder),
                settingsFacade.get(SKeys.advanced.sort.strict),
                settingsFacade.get(SKeys.advanced.scanLog.useScanLog),
                settingsFacade.get(SKeys.advanced.scanLog.scanLogRetention),
                SKeys.advanced.scanLog.scanLogRetention.defaultValue(),
                settingsFacade.get(SKeys.advanced.scanLog.useScanEvents),
                settingsFacade.get(SKeys.advanced.scanLog.measureMemory));
        Mockito.clearInvocations(scanLogDao);
        ArgumentCaptor<ScanEvent> eventCap = ArgumentCaptor.forClass(ScanEvent.class);
        Mockito.doNothing().when(scanLogDao).createScanEvent(eventCap.capture());
        scanHelper.createScanEvent(context, ScanEvent.Type.PARSE_FILE_STRUCTURE, null);
        assertEquals(-1, eventCap.getValue().freeMemory());

        // With memory metering
        settingsFacade = SettingsFacadeBuilder
            .create()
            .withBoolean(SKeys.musicFolder.scan.ignoreFileTimestamps,
                    SKeys.musicFolder.scan.ignoreFileTimestamps.defaultValue())
            .withString(SKeys.podcast.folder, SKeys.podcast.folder.defaultValue())
            .withBoolean(SKeys.advanced.sort.strict, SKeys.advanced.sort.strict.defaultValue())
            .withBoolean(SKeys.advanced.scanLog.useScanLog,
                    SKeys.advanced.scanLog.useScanLog.defaultValue())
            .withInt(SKeys.advanced.scanLog.scanLogRetention,
                    SKeys.advanced.scanLog.scanLogRetention.defaultValue())
            .withBoolean(SKeys.advanced.scanLog.useScanEvents, true)
            .withBoolean(SKeys.advanced.scanLog.measureMemory, true)
            .build();
        init();
        context = new ScanContext(startDate,
                settingsFacade.get(SKeys.musicFolder.scan.ignoreFileTimestamps),
                settingsFacade.get(SKeys.podcast.folder),
                settingsFacade.get(SKeys.advanced.sort.strict),
                settingsFacade.get(SKeys.advanced.scanLog.useScanLog),
                settingsFacade.get(SKeys.advanced.scanLog.scanLogRetention),
                SKeys.advanced.scanLog.scanLogRetention.defaultValue(),
                settingsFacade.get(SKeys.advanced.scanLog.useScanEvents),
                settingsFacade.get(SKeys.advanced.scanLog.measureMemory));
        Mockito.clearInvocations(scanLogDao);
        eventCap = ArgumentCaptor.forClass(ScanEvent.class);
        Mockito.doNothing().when(scanLogDao).createScanEvent(eventCap.capture());
        scanHelper.createScanEvent(context, ScanEvent.Type.PARSE_FILE_STRUCTURE, null);
        assertNotEquals(-1, eventCap.getValue().freeMemory());
    }

    @Test
    void testInvokeUpdateOrder() {

        MediaFileRecord m1 = new MediaFileRecord();
        m1.setPathString("path1");
        m1.setPresent(true);
        m1.setOrder(1);
        MediaFileRecord m2 = new MediaFileRecord();
        m2.setPathString("path2");
        m2.setPresent(true);
        m2.setOrder(2);
        MediaFileRecord m3 = new MediaFileRecord();
        m3.setPathString("path3");
        m3.setPresent(true);
        m3.setOrder(3);

        SettingsFacade settingsFacade = SettingsFacadeBuilder.create().build();
        ServerLocaleProvider serverLocaleProvider = new ServerLocaleManager(settingsFacade);
        MetadataReadingProcessor proc = mock(MetadataReadingProcessor.class);
        ComparatorsFacade comparatorsFacade = new ComparatorsFacade(settingsFacade,
                serverLocaleProvider, proc);
        ScannerComparators scannerComparators = new ScannerComparators(comparatorsFacade);
        ArgumentCaptor<MediaFileRecord> captor = ArgumentCaptor.forClass(MediaFileRecord.class);
        Mockito.when(mediaFileRecordStore.updateOrder(captor.capture())).thenReturn(1);

        int count = scanHelper
            .invokeUpdateOrder(Arrays.asList(m2, m3, m1), scannerComparators.songsDefault(),
                    mediaFileRecordStore::updateOrder);
        assertEquals(3, count);

        List<MediaFileRecord> result = captor.getAllValues();
        assertEquals(3, result.size());
        assertEquals("path1", result.get(0).getPathString());
        assertEquals("path2", result.get(1).getPathString());
        assertEquals("path3", result.get(2).getPathString());

        captor = ArgumentCaptor.forClass(MediaFileRecord.class);
        Mockito.when(mediaFileRecordStore.updateOrder(captor.capture())).thenReturn(1);
        scanHelper
            .invokeUpdateOrder(result, scannerComparators.songsDefault(),
                    mediaFileRecordStore::updateOrder);
        assertEquals(0, captor.getAllValues().size());

        m1.setOrder(3);
        m2.setOrder(2);
        m3.setOrder(1);
        count = scanHelper
            .invokeUpdateOrder(Arrays.asList(m1, m2, m3), scannerComparators.songsDefault(),
                    mediaFileRecordStore::updateOrder);
        assertEquals(2, count);
        result = captor.getAllValues();
        assertEquals(2, result.size());
        assertEquals("path1", result.get(0).getPathString());
        assertEquals(1, result.get(0).getOrder());
        assertEquals("path3", result.get(1).getPathString());
        assertEquals(3, result.get(1).getOrder());

        captor = ArgumentCaptor.forClass(MediaFileRecord.class);
        Mockito.when(mediaFileRecordStore.updateOrder(captor.capture())).thenReturn(1);
        scanHelper
            .invokeUpdateOrder(result, scannerComparators.songsDefault(),
                    mediaFileRecordStore::updateOrder);
        result = captor.getAllValues();
        assertEquals(1, result.size());
        assertEquals("path3", result.get(0).getPathString());
        assertEquals(2, result.get(0).getOrder());

        captor = ArgumentCaptor.forClass(MediaFileRecord.class);
        Mockito.when(mediaFileRecordStore.updateOrder(captor.capture())).thenReturn(1);
        scanHelper
            .invokeUpdateOrder(result, scannerComparators.songsDefault(),
                    mediaFileRecordStore::updateOrder);
        result = captor.getAllValues();
        assertEquals(1, result.size());
        assertEquals(1, result.get(0).getOrder());

        captor = ArgumentCaptor.forClass(MediaFileRecord.class);
        Mockito.when(mediaFileRecordStore.updateOrder(captor.capture())).thenReturn(1);
        scanHelper
            .invokeUpdateOrder(result, scannerComparators.songsDefault(),
                    mediaFileRecordStore::updateOrder);
        result = captor.getAllValues();
        assertEquals(0, result.size());
    }
}
