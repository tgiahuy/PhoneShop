package com.phoneshop.service;

import com.phoneshop.entity.Order;
import com.phoneshop.entity.OrderItem;
import com.phoneshop.repository.OrderRepository;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrderMailService {

    private final JavaMailSender mailSender;
    private final OrderRepository orderRepository;

    @Value("${phoneshop.mail.enabled:false}")
    private boolean mailEnabled;

    @Value("${spring.mail.username:}")
    private String mailFrom;

    @Value("${phoneshop.mail.bcc:}")
    private String bccCsv;

    /** Sau thanh toán VNPay / online thành công */
    public void sendPaymentSuccessEmail(Long orderId) {
        send(orderId, true);
    }

    /** Sau đặt hàng (COD, chuyển khoản, … — không gửi cho VNPay ở bước tạo đơn để tránh trùng) */
    public void sendOrderPlacedEmail(Long orderId) {
        send(orderId, false);
    }

    private void send(Long orderId, boolean paymentJustCompleted) {
        if (!mailEnabled || mailFrom == null || mailFrom.isBlank()) {
            log.debug("Skip order email (phoneshop.mail.enabled=false hoặc chưa cấu hình spring.mail.username). orderId={}", orderId);
            return;
        }
        Optional<Order> opt = orderRepository.findByIdWithDetails(orderId);
        if (opt.isEmpty()) {
            log.warn("Order {} not found for email", orderId);
            return;
        }
        Order order = opt.get();
        if (order.getUser() == null || order.getUser().getEmail() == null || order.getUser().getEmail().isBlank()) {
            return;
        }
        String to = order.getUser().getEmail();
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            helper.setFrom(mailFrom);
            helper.setTo(to);
            if (bccCsv != null && !bccCsv.isBlank()) {
                String[] bcc = Arrays.stream(bccCsv.split(","))
                        .map(String::trim)
                        .filter(s -> !s.isEmpty())
                        .toArray(String[]::new);
                if (bcc.length > 0) {
                    helper.setBcc(bcc);
                }
            }
            String subject = paymentJustCompleted
                    ? "[PhoneShop] Thanh toán thành công — Đơn #" + order.getId()
                    : "[PhoneShop] Đã nhận đơn hàng #" + order.getId();
            helper.setSubject(subject);
            helper.setText(buildHtml(order, paymentJustCompleted), true);
            mailSender.send(message);
            log.info("Đã gửi email đơn {} tới {}", orderId, to);
        } catch (Exception e) {
            log.error("Gửi email đơn {} thất bại: {}", orderId, e.getMessage());
        }
    }

    private static String buildHtml(Order order, boolean paymentJustCompleted) {
        NumberFormat vnd = NumberFormat.getCurrencyInstance(new Locale("vi", "VN"));
        StringBuilder rows = new StringBuilder();
        if (order.getItems() != null) {
            for (OrderItem i : order.getItems()) {
                String name = i.getProduct() != null ? i.getProduct().getName() : "Sản phẩm";
                BigDecimal sub = i.getPrice().multiply(BigDecimal.valueOf(i.getQuantity()));
                rows.append("<tr><td>").append(escapeHtml(name)).append("</td><td style='text-align:center'>")
                        .append(i.getQuantity()).append("</td><td>")
                        .append(vnd.format(sub)).append("</td></tr>");
            }
        }
        String intro = paymentJustCompleted
                ? "<p>Thanh toán của bạn đã <strong>thành công</strong>.</p>"
                : "<p>Cảm ơn bạn đã đặt hàng tại PhoneShop.</p>";

        return "<html><body style='font-family:system-ui,sans-serif;font-size:14px'>"
                + "<h2 style='color:#1e293b'>Xác nhận đơn hàng</h2>"
                + intro
                + "<p><strong>Mã đơn:</strong> #" + order.getId() + "<br>"
                + "<strong>Phương thức thanh toán:</strong> " + escapeHtml(order.getPaymentMethod().name()) + "<br>"
                + "<strong>Tổng thanh toán:</strong> " + vnd.format(order.getFinalPrice()) + "</p>"
                + "<table border='1' cellpadding='8' cellspacing='0' style='border-collapse:collapse;width:100%;max-width:640px'>"
                + "<thead><tr style='background:#f1f5f9'><th>Sản phẩm</th><th>SL</th><th>Tạm tính</th></tr></thead>"
                + "<tbody>"
                + rows
                + "</tbody></table>"
                + "<p style='color:#64748b;font-size:12px;margin-top:24px'>Đây là email tự động, vui lòng không trả lời trực tiếp.</p>"
                + "</body></html>";
    }

    private static String escapeHtml(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}
