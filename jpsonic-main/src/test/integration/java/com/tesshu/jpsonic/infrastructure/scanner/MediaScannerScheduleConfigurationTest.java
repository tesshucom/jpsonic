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
 * (C) 2021 tesshucom
 */

package com.tesshu.jpsonic.infrastructure.scanner;

import static com.tesshu.jpsonic.service.ServiceMockUtils.mock;
import static org.junit.Assert.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.URISyntaxException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoField;
import java.time.temporal.ChronoUnit;

import ch.qos.logback.classic.Level;
import com.tesshu.jpsonic.TestCaseUtils;
import com.tesshu.jpsonic.domain.provider.state.ScannerManager;
import com.tesshu.jpsonic.infrastructure.db.DatabaseTimeTestUtils;
import com.tesshu.jpsonic.infrastructure.settings.SKeys;
import com.tesshu.jpsonic.infrastructure.settings.SettingsFacade;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.Trigger;
import org.springframework.scheduling.TriggerContext;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;
import org.springframework.scheduling.config.TriggerTask;

@SuppressWarnings("PMD.TooManyStaticImports")
class MediaScannerScheduleConfigurationTest {

    private SettingsFacade settingsFacade;
    private ScannerManager scannerManager;
    private ScannerManagerScheduleConfiguration configuration;

    private LocalDateTime now;

    @BeforeEach
    void setup() throws URISyntaxException {
        settingsFacade = mock(SettingsFacade.class);
        when(settingsFacade.get(SKeys.musicFolder.scan.indexCreationHour)).thenReturn(0);
        scannerManager = mock(ScannerManager.class);
        configuration = new ScannerManagerScheduleConfiguration(mock(TaskScheduler.class),
                settingsFacade, scannerManager, DatabaseTimeTestUtils.createDatabaseTime());
        now = LocalDateTime.now();
        TestCaseUtils.setLogLevel(ScannerManagerScheduleConfiguration.class, Level.TRACE);
    }

    @AfterEach
    void tearDown() {
        TestCaseUtils.setLogLevel(ScannerManagerScheduleConfiguration.class, Level.WARN);
    }

    @Test
    void testCreateFirstTime() {
        LocalDateTime firstTime = configuration
            .createFirstTime()
            .atZone(ZoneId.systemDefault())
            .toLocalDateTime();
        assertEquals(now.plus(1, ChronoUnit.DAYS).getDayOfMonth(), firstTime.getDayOfMonth());
        assertEquals(0, firstTime.getHour());
        assertEquals(0, firstTime.getMinute());

        // Date verify is simplified (coverage may not be available depending on system
        // time)
        int hour = 23;
        when(settingsFacade.get(SKeys.musicFolder.scan.indexCreationHour)).thenReturn(hour);

        firstTime = configuration
            .createFirstTime()
            .atZone(ZoneId.systemDefault())
            .toLocalDateTime();
        assertEquals(now
            .plus(now.compareTo(now.withHour(hour).withMinute(0).withSecond(0)) > 0 ? 1 : 0,
                    ChronoUnit.DAYS)
            .getDayOfMonth(), firstTime.get(ChronoField.DAY_OF_MONTH));
        assertEquals(11, firstTime.get(ChronoField.HOUR_OF_AMPM));
        assertEquals(23, firstTime.get(ChronoField.HOUR_OF_DAY));
        assertEquals(0, firstTime.get(ChronoField.MINUTE_OF_HOUR));
    }

    @Nested
    class ConfigureTasksTest {

        @Test
        void testExecutionTime() {
            ScheduledTaskRegistrar registrar = new ScheduledTaskRegistrar();
            configuration.configureTasks(registrar);
            assertNotNull(registrar.getScheduler());
            assertEquals(0, registrar.getCronTaskList().size());
            assertEquals(0, registrar.getFixedDelayTaskList().size());
            assertEquals(0, registrar.getFixedRateTaskList().size());
            assertEquals(0, registrar.getScheduledTasks().size());
            assertEquals(1, registrar.getTriggerTaskList().size());

            TriggerTask task = registrar.getTriggerTaskList().get(0);
            assertNotNull(task.getRunnable());

            // Confirmation of scan startup
            task.getRunnable().run();
            verify(scannerManager, times(1)).scanLibrary();
            clearInvocations(scannerManager);

            Trigger trigger = task.getTrigger();
            TriggerContext triggerContext = mock(TriggerContext.class);

            // Operation check at the first startup
            Instant firstTime = trigger.nextExecution(triggerContext);
            LocalDateTime firstDateTime = Instant
                .ofEpochMilli(firstTime.toEpochMilli())
                .atZone(ZoneId.systemDefault())
                .toLocalDateTime();
            assertEquals(now.plus(1, ChronoUnit.DAYS).getDayOfMonth(),
                    firstDateTime.getDayOfMonth());
            assertEquals(0, firstDateTime.getHour());
            assertEquals(0, firstDateTime.getMinute());

            int hour = 23;
            when(settingsFacade.get(SKeys.musicFolder.scan.indexCreationHour)).thenReturn(hour);
            firstTime = trigger.nextExecution(triggerContext);
            firstDateTime = Instant
                .ofEpochMilli(firstTime.toEpochMilli())
                .atZone(ZoneId.systemDefault())
                .toLocalDateTime();
            assertEquals(now
                .plus(now.compareTo(now.withHour(hour).withMinute(0).withSecond(0)) > 0 ? 1 : 0,
                        ChronoUnit.DAYS)
                .getDayOfMonth(), firstDateTime.getDayOfMonth());
            assertEquals(hour, firstDateTime.getHour());
            assertEquals(0, firstDateTime.getMinute());

            // Operation check at the second and subsequent startups
            when(triggerContext.lastCompletion()).thenReturn(firstTime);
            LocalDateTime secondDateTime = Instant
                .ofEpochMilli(trigger.nextExecution(triggerContext).toEpochMilli())
                .atZone(ZoneId.systemDefault())
                .toLocalDateTime();

            assertEquals(hour, secondDateTime.getHour());
            assertEquals(0, secondDateTime.getMinute());

            // Whether the date is one day ahead
            assertEquals(firstDateTime.plus(1, ChronoUnit.DAYS).getDayOfMonth(),
                    secondDateTime.getDayOfMonth());
            verify(scannerManager, never()).scanLibrary();
        }

        /**
         * Unlike legacy servers, Jpsonic has an optional boot scan. The default is
         * false because there are cases where problems occur when starting Docker.
         */
        @Test
        void testScanOnBoot() {
            System.setProperty("jpsonic.scan.onboot", "true");
            ScheduledTaskRegistrar registrar = new ScheduledTaskRegistrar();
            configuration.configureTasks(registrar);
            Trigger trigger = registrar.getTriggerTaskList().get(0).getTrigger();

            TriggerContext triggerContext = mock(TriggerContext.class);
            when(scannerManager.neverScanned()).thenReturn(false);
            trigger.nextExecution(triggerContext);
            verify(scannerManager, never()).scanLibrary();

            when(scannerManager.neverScanned()).thenReturn(true);
            trigger.nextExecution(triggerContext);
            verify(scannerManager, times(1)).scanLibrary();
        }
    }
}
