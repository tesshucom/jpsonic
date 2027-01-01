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

package com.tesshu.jpsonic.controller;

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Optional;
import java.util.stream.Collectors;

import com.tesshu.jpsonic.SuppressFBWarnings;
import com.tesshu.jpsonic.controller.form.MusicFolderSettingsCommand;
import com.tesshu.jpsonic.domain.event.lifecycle.MusicFolderChangedEvent;
import com.tesshu.jpsonic.domain.model.MusicFolder;
import com.tesshu.jpsonic.domain.provider.resource.MusicFolderProvider;
import com.tesshu.jpsonic.domain.provider.state.ScannerManager;
import com.tesshu.jpsonic.domain.registrar.MusicFolderRegistrar;
import com.tesshu.jpsonic.infrastructure.db.DatabaseTime;
import com.tesshu.jpsonic.infrastructure.filesystem.FileSystemSKeys;
import com.tesshu.jpsonic.infrastructure.filesystem.RootPathEntryGuard;
import com.tesshu.jpsonic.infrastructure.settings.SKeys;
import com.tesshu.jpsonic.infrastructure.settings.SettingsFacade;
import com.tesshu.jpsonic.persistence.core.entity.User;
import com.tesshu.jpsonic.persistence.core.entity.UserSettings;
import com.tesshu.jpsonic.service.ShareService;
import com.tesshu.jpsonic.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import org.apache.commons.lang3.StringUtils;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.ObjectUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.view.RedirectView;

/**
 * Controller for the page used to administrate the set of music folders.
 *
 * @author Sindre Mehus
 */
@Controller
@RequestMapping({ "/musicFolderSettings", "/musicFolderSettings.view" })
public class MusicFolderSettingsController {

    private final SettingsFacade settingsFacade;
    private final MusicFolderProvider musicFolderProvider;
    private final MusicFolderRegistrar musicFolderRegistrar;
    private final UserService userService;
    private final ScannerManager scannerManager;
    private final ShareService shareService;
    private final OutlineHelpSelector outlineHelpSelector;
    private final DatabaseTime databaseTime;
    private final ApplicationEventPublisher eventPublisher;

    public MusicFolderSettingsController(SettingsFacade settingsFacade,
            MusicFolderProvider musicFolderProvider, MusicFolderRegistrar musicFolderRegistrar,
            UserService userService, ScannerManager mediaScannerService, ShareService shareService,
            OutlineHelpSelector outlineHelpSelector, DatabaseTime databaseTime,
            ApplicationEventPublisher eventPublisher) {
        super();
        this.settingsFacade = settingsFacade;
        this.musicFolderProvider = musicFolderProvider;
        this.musicFolderRegistrar = musicFolderRegistrar;
        this.userService = userService;
        this.scannerManager = mediaScannerService;
        this.shareService = shareService;
        this.outlineHelpSelector = outlineHelpSelector;
        this.databaseTime = databaseTime;
        this.eventPublisher = eventPublisher;
    }

    @ModelAttribute
    protected void formBackingObject(HttpServletRequest request,
            @RequestParam(value = Attributes.Request.NameConstants.SCAN_NOW, required = false) String scanNow,
            @RequestParam(value = Attributes.Request.NameConstants.SCAN_CANCEL, required = false) String scanCancel,
            @RequestParam(value = Attributes.Request.NameConstants.EXPUNGE, required = false) String expunge,
            @RequestParam(value = Attributes.Request.NameConstants.UPWARD, required = false) Integer id,
            @RequestParam(Attributes.Request.NameConstants.TOAST) Optional<Boolean> toast,
            Model model) {
        if (!ObjectUtils.isEmpty(scanNow)) {
            eventPublisher.publishEvent(new MusicFolderChangedEvent());
            scannerManager.scanLibrary();
        }
        if (!ObjectUtils.isEmpty(scanCancel)) {
            scannerManager.requestCancellation();

        }
        if (!ObjectUtils.isEmpty(id)) {
            musicFolderRegistrar.moveFolderOrderUp(databaseTime.now(), id);
        }

        MusicFolderSettingsCommand command = new MusicFolderSettingsCommand();

        // Specify folder
        command
            .setMusicFolders(musicFolderProvider
                .findAllMusicFoldersIncludingNonExisting()
                .stream()
                .map(MusicFolderSettingsCommand.MusicFolderInfo::new)
                .collect(Collectors.toCollection(ArrayList::new)));
        command.setNewMusicFolder(new MusicFolderSettingsCommand.MusicFolderInfo());

        // Run a scan
        scannerManager.getLastScanEventType().ifPresent(command::setLastScanEventType);
        command
            .setIgnoreFileTimestamps(
                    settingsFacade.get(SKeys.musicFolder.scan.ignoreFileTimestamps));
        command
            .setInterval(String
                .valueOf(settingsFacade.get(SKeys.musicFolder.scan.indexCreationInterval)));
        command
            .setHour(String.valueOf(settingsFacade.get(SKeys.musicFolder.scan.indexCreationHour)));

        // Exclusion settings
        command.setExcludePatternString(settingsFacade.get(FileSystemSKeys.excludePatternString));
        command.setIgnoreSymLinks(settingsFacade.get(FileSystemSKeys.ignoreSymlinks));

        // for view page control
        command.setUseRadio(settingsFacade.get(SKeys.general.legacy.useRadio));
        command
            .setUseDatabaseSettings(settingsFacade.get(SKeys.general.legacy.useDatabaseSettings));
        toast.ifPresent(command::setShowToast);
        command.setShareCount(shareService.getAllShares().size());

        User user = userService.getCurrentUserStrict(request);
        command
            .setShowOutlineHelp(outlineHelpSelector.isShowOutlineHelp(request, user.getUsername()));
        UserSettings userSettings = userService.getUserSettings(user.getUsername());
        command.setOpenDetailSetting(userSettings.isOpenDetailSetting());
        command.setScanning(scannerManager.isScanning());
        command.setCancel(scannerManager.isCancellationRequested());

        model.addAttribute(Attributes.Model.Command.VALUE, command);
    }

    @GetMapping
    protected String get() {
        return "musicFolderSettings";
    }

    @SuppressWarnings("PMD.CognitiveComplexity") // TODO
    @PostMapping
    protected ModelAndView post(
            @ModelAttribute(Attributes.Model.Command.VALUE) MusicFolderSettingsCommand command,
            RedirectAttributes redirectAttributes) {

        final ModelAndView result = new ModelAndView(
                new RedirectView(ViewName.MUSIC_FOLDER_SETTINGS.value()));
        if (scannerManager.isScanning()) {
            return result;
        }

        Instant executed = databaseTime.now();

        // Specify folder
        for (MusicFolderSettingsCommand.MusicFolderInfo musicFolderInfo : command
            .getMusicFolders()) {
            if (musicFolderInfo.isDelete()) {
                musicFolderRegistrar.delete(executed, musicFolderInfo.getId());
            } else {
                toMusicFolder(musicFolderInfo)
                    .ifPresent(folder -> musicFolderRegistrar
                        .updateMusicFolder(executed, musicFolderInfo.getId(),
                                musicFolderInfo.getPath(), musicFolderInfo.getName(),
                                musicFolderInfo.isEnabled(), false));
            }
        }

        createMusicFolder: if (command.getNewMusicFolder() != null
                && StringUtils.isNotBlank(command.getNewMusicFolder().getPath())) {

            Optional<String> validated = RootPathEntryGuard
                .validateFolderPath(StringUtils.trimToNull(command.getNewMusicFolder().getPath()));
            if (validated.isEmpty()) {
                break createMusicFolder;
            }

            Path newPath = Path.of(validated.get());
            if (musicFolderProvider
                .findAllMusicFoldersIncludingNonExisting()
                .stream()
                .anyMatch(old -> old.toPath().equals(newPath) || old.toPath().startsWith(newPath)
                        || newPath.startsWith(old.toPath()))) {
                break createMusicFolder;
            }

            String name = StringUtils.trimToNull(command.getNewMusicFolder().getName());
            if (name == null) {
                name = newPath.getFileName().toString();
            }

            musicFolderRegistrar
                .createMusicFolder(executed, newPath.toString(), name,
                        command.getNewMusicFolder().isEnabled(), false);
        }

        // Run a scan
        settingsFacade
            .staging(SKeys.musicFolder.scan.ignoreFileTimestamps, command.isIgnoreFileTimestamps());
        settingsFacade
            .staging(SKeys.musicFolder.scan.indexCreationInterval,
                    Integer.parseInt(command.getInterval()));
        settingsFacade
            .staging(SKeys.musicFolder.scan.indexCreationHour, Integer.parseInt(command.getHour()));

        // Exclusion settings
        settingsFacade
            .staging(FileSystemSKeys.excludePatternString, command.getExcludePatternString());
        settingsFacade.staging(FileSystemSKeys.ignoreSymlinks, command.isIgnoreSymLinks());

        settingsFacade.commitAll();

        // for view page control
        redirectAttributes.addFlashAttribute(Attributes.Redirect.RELOAD_FLAG.value(), true);

        return result;
    }

    @SuppressFBWarnings(value = "NP_NULL_ON_SOME_PATH_FROM_RETURN_VALUE", justification = "Validated.")
    public Optional<MusicFolder> toMusicFolder(MusicFolderSettingsCommand.MusicFolderInfo info) {
        Optional<String> validated = RootPathEntryGuard
            .validateFolderPath(StringUtils.trimToNull(info.getPath()));
        if (validated.isEmpty()) {
            return Optional.empty();
        }

        Path newPath = Path.of(validated.get());
        if (musicFolderProvider
            .findAllMusicFoldersIncludingNonExisting()
            .stream()
            .anyMatch(old -> !old.toPath().equals(newPath)
                    && (old.toPath().startsWith(newPath) || newPath.startsWith(old.toPath())))) {
            return Optional.empty();
        }

        String name = StringUtils.trimToNull(info.getName());
        if (name == null) {
            name = newPath.getFileName().toString();
        }
        return Optional
            .of(new MusicFolder(info.getId(), validated.get(), name, info.isEnabled(),
                    databaseTime.now(), info.getFolderOrder(), false));
    }
}
