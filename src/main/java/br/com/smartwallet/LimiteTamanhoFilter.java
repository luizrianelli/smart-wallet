package br.com.smartwallet;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Recusa corpos de requisição grandes demais antes de qualquer processamento (proteção contra sobrecarga). */
@Component @Order(Ordered.HIGHEST_PRECEDENCE)
public class LimiteTamanhoFilter extends OncePerRequestFilter {
    static final long MAXIMO_BYTES=256*1024;
    @Override
    protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain)
            throws ServletException,IOException {
        long tamanho=request.getContentLengthLong();
        boolean semTamanho=tamanho<0 && request.getHeader("Transfer-Encoding")!=null;
        if(tamanho>MAXIMO_BYTES || semTamanho) {
            response.sendError(HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE,"Requisição grande demais.");
            return;
        }
        chain.doFilter(request,response);
    }
}
