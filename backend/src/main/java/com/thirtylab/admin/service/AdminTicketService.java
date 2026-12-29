package com.thirtylab.admin.service;

import com.thirtylab.account.model.User;
import com.thirtylab.account.service.UserService;
import com.thirtylab.admin.dto.AdminTicketResponse;
import com.thirtylab.betting.model.Ticket;
import com.thirtylab.betting.service.TicketQueryService;
import com.thirtylab.common.BusinessException;
import com.thirtylab.common.ErrorCode;
import com.thirtylab.common.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/** 後台的注單查詢（唯讀）：注單來自 betting，帳號、暱稱來自 account */
@Service
@RequiredArgsConstructor
public class AdminTicketService {

    private final TicketQueryService ticketQueryService;
    private final UserService userService;

    public PageResult<AdminTicketResponse> search(TicketQueryService.Filter filter, int page, int size) {
        Page<Ticket> tickets = ticketQueryService.search(filter, page, size);
        Map<String, User> users = userService.byIds(tickets.getContent().stream().map(Ticket::getUserId).distinct().toList());
        return PageResult.of(tickets.map(t -> {
            User u = users.get(t.getUserId());
            return AdminTicketResponse.summary(t, u == null ? null : u.getUsername(), u == null ? null : u.getNickname());
        }));
    }

    public AdminTicketResponse detail(String ticketId) {
        Ticket t = ticketQueryService.find(ticketId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        User u = userService.byIds(List.of(t.getUserId())).get(t.getUserId());
        return AdminTicketResponse.detail(t, u == null ? null : u.getUsername(), u == null ? null : u.getNickname());
    }
}
