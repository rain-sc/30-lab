package com.thirtylab.admin.service;

import com.thirtylab.admin.dto.AdminSettingsResponse;
import com.thirtylab.admin.dto.GameSettingsResponse;
import com.thirtylab.admin.dto.UpdateSettingsRequest;
import com.thirtylab.admin.model.Admin;
import com.thirtylab.admin.repository.AdminRepository;
import com.thirtylab.common.PageResult;
import com.thirtylab.config.GameProperties;
import com.thirtylab.draw.service.DrawService;
import com.thirtylab.settings.model.GameSettings;
import com.thirtylab.settings.service.GameSettingsService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AdminSettingsService {

    private final GameSettingsService settingsService;
    private final DrawService drawService;
    private final GameProperties gameProperties;
    private final AdminRepository adminRepository;

    public AdminSettingsResponse get(Instant now) {
        GameSettings latest = settingsService.current();
        String drawNo = drawService.slotAt(now).drawNo();
        int drawVersion = drawService.settingsFor(drawNo).getVersion();
        return new AdminSettingsResponse(
                toResponse(latest, usernames(latest)),
                new AdminSettingsResponse.CurrentDraw(drawNo, drawVersion),
                new AdminSettingsResponse.Structural(gameProperties.maxNumber(), gameProperties.pointsPerBet(),
                        gameProperties.drawInterval().toSeconds(), gameProperties.bettingCutoff().toSeconds()));
    }

    public PageResult<GameSettingsResponse> history(int page, int size) {
        Page<GameSettings> versions = settingsService.history(page, size);
        Map<String, String> names = usernames(versions.getContent().toArray(GameSettings[]::new));
        return PageResult.of(versions.map(s -> toResponse(s, names)));
    }

    public GameSettingsResponse update(UpdateSettingsRequest req, String adminId) {
        GameSettings saved = settingsService.update(req.prizes(), req.betting(), req.bonuses(), adminId);
        return toResponse(saved, usernames(saved));
    }

    public GameSettingsResponse updateDrawWeights(java.util.List<Integer> weights, String adminId) {
        GameSettings saved = settingsService.updateDrawWeights(weights, adminId);
        return toResponse(saved, usernames(saved));
    }

    private static GameSettingsResponse toResponse(GameSettings s, Map<String, String> names) {
        return GameSettingsResponse.of(s, s.getCreatedBy() == null ? null : names.get(s.getCreatedBy()));
    }

    private Map<String, String> usernames(GameSettings... settings) {
        var ids = java.util.Arrays.stream(settings).map(GameSettings::getCreatedBy).filter(Objects::nonNull).distinct().toList();
        return adminRepository.findAllById(ids).stream().collect(Collectors.toMap(Admin::getId, Admin::getUsername));
    }
}
