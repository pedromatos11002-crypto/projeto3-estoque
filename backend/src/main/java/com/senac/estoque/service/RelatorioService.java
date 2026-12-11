package com.senac.estoque.service;

import com.senac.estoque.model.Relatorio;
import com.senac.estoque.repository.RelatorioRepository;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

@Service
public class RelatorioService {
    public static final long MAX_PDF_BYTES = 10L * 1024 * 1024;
    private static final int MAX_NAME_LENGTH = 120;
    private static final byte[] PDF_HEADER = "%PDF-".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    private static final byte[] PDF_EOF = "%%EOF".getBytes(java.nio.charset.StandardCharsets.US_ASCII);

    private final RelatorioRepository relatorioRepository;
    private final PdfProcessingGuard pdfProcessingGuard;

    public RelatorioService(RelatorioRepository relatorioRepository, PdfProcessingGuard pdfProcessingGuard) {
        this.relatorioRepository = relatorioRepository;
        this.pdfProcessingGuard = pdfProcessingGuard;
    }

    public List<Relatorio> listarTodos() {
        return relatorioRepository.findAll(Sort.by(Sort.Direction.DESC, "dataGeracao"));
    }

    public Relatorio salvar(MultipartFile arquivo, String nome, String userKey) throws IOException {
        try (PdfProcessingGuard.Lease ignored = pdfProcessingGuard.acquire(userKey)) {
            if (arquivo == null || arquivo.isEmpty()) {
                throw new IllegalArgumentException("Selecione um arquivo PDF.");
            }
            if (arquivo.getSize() > MAX_PDF_BYTES) {
                throw new IllegalArgumentException("O arquivo excede o limite de 10 MB.");
            }

            validarExtensao(arquivo.getOriginalFilename());
            validarMimeType(arquivo.getContentType());
            Path arquivoTemporario = Files.createTempFile("estoque-pdf-", ".pdf");
            try {
                copiarComLimite(arquivo, arquivoTemporario);
                long tamanho = Files.size(arquivoTemporario);
                if (tamanho == 0) {
                    throw new IllegalArgumentException("O arquivo PDF está vazio.");
                }
                byte[] conteudo = Files.readAllBytes(arquivoTemporario);
                validarConteudoPdf(conteudo, arquivoTemporario);

                Relatorio relatorio = new Relatorio();
                relatorio.setNome(nomeSeguroParaDownload(nome));
                relatorio.setDataGeracao(LocalDateTime.now());
                relatorio.setMimeType("application/pdf");
                relatorio.setTamanhoBytes(tamanho);
                relatorio.setConteudoPdf(conteudo);
                return relatorioRepository.save(relatorio);
            } finally {
                Files.deleteIfExists(arquivoTemporario);
            }
        }
    }

    private void copiarComLimite(MultipartFile arquivo, Path destino) throws IOException {
        try (InputStream input = arquivo.getInputStream(); OutputStream output = Files.newOutputStream(destino)) {
            byte[] buffer = new byte[8192];
            long total = 0;
            int lidos;
            while ((lidos = input.read(buffer)) != -1) {
                total += lidos;
                if (total > MAX_PDF_BYTES) {
                    throw new IllegalArgumentException("O arquivo excede o limite de 10 MB.");
                }
                output.write(buffer, 0, lidos);
            }
        }
    }

    private void validarExtensao(String originalFilename) {
        if (originalFilename == null || originalFilename.isBlank()) {
            throw new IllegalArgumentException("Informe o nome do arquivo PDF.");
        }
        int separator = Math.max(originalFilename.lastIndexOf('/'), originalFilename.lastIndexOf('\\'));
        String basename = originalFilename.substring(separator + 1);
        if (basename.length() > 255 || !basename.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            throw new IllegalArgumentException("Envie um arquivo com extensÃ£o .pdf.");
        }
    }

    private void validarMimeType(String contentType) {
        String mime = contentType == null ? "" : contentType.split(";", 2)[0].trim();
        if (!"application/pdf".equalsIgnoreCase(mime)) {
            throw new IllegalArgumentException("O tipo do arquivo deve ser application/pdf.");
        }
    }

    private void validarConteudoPdf(byte[] conteudo, Path arquivoTemporario) {
        if (!comecaCom(conteudo, PDF_HEADER) || !contemEofNoFinal(conteudo)) {
            throw new IllegalArgumentException("O arquivo enviado nÃ£o Ã© um PDF vÃ¡lido ou estÃ¡ corrompido.");
        }
        try (PDDocument documento = Loader.loadPDF(arquivoTemporario.toFile(),
                IOUtils.createTempFileOnlyStreamCache())) {
            if (documento.getNumberOfPages() < 1) {
                throw new IllegalArgumentException("O PDF precisa conter ao menos uma pÃ¡gina.");
            }
        } catch (IOException | RuntimeException exception) {
            throw new IllegalArgumentException("O arquivo enviado nÃ£o Ã© um PDF vÃ¡lido ou estÃ¡ corrompido.");
        }
    }

    private boolean comecaCom(byte[] value, byte[] prefix) {
        if (value.length < prefix.length) return false;
        for (int i = 0; i < prefix.length; i++) {
            if (value[i] != prefix[i]) return false;
        }
        return true;
    }

    private boolean contemEofNoFinal(byte[] value) {
        int start = Math.max(0, value.length - 2048);
        for (int i = start; i <= value.length - PDF_EOF.length; i++) {
            boolean matches = true;
            for (int j = 0; j < PDF_EOF.length; j++) {
                if (value[i + j] != PDF_EOF[j]) {
                    matches = false;
                    break;
                }
            }
            if (matches) return true;
        }
        return false;
    }

    public static String nomeSeguroParaDownload(String nome) {
        String candidate = nome == null || nome.isBlank() ? "relatorio.pdf" : nome.trim();
        int separator = Math.max(candidate.lastIndexOf('/'), candidate.lastIndexOf('\\'));
        candidate = candidate.substring(separator + 1)
                .replaceAll("[\\p{Cntrl}<>:\"/\\\\|?*]", "_")
                .replaceAll("\\s+", " ")
                .replaceAll("^\\.+", "")
                .trim();

        if (candidate.isBlank()) candidate = "relatorio.pdf";
        if (!candidate.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            int extension = candidate.lastIndexOf('.');
            if (extension > 0) candidate = candidate.substring(0, extension);
            candidate += ".pdf";
        }

        String base = candidate.substring(0, candidate.length() - 4);
        if (base.length() > MAX_NAME_LENGTH - 4) base = base.substring(0, MAX_NAME_LENGTH - 4);
        base = base.replaceAll("[ .]+$", "");
        if (base.isBlank()) base = "relatorio";
        if (base.matches("(?i)^(CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9])$")) base = "_" + base;
        return base + ".pdf";
    }

    public Relatorio buscarPorId(Long id) {
        return relatorioRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("RelatÃ³rio nÃ£o encontrado."));
    }

    public void excluir(Long id) {
        if (relatorioRepository.findById(id).isEmpty()) {
            throw new IllegalArgumentException("RelatÃ³rio nÃ£o encontrado.");
        }
        relatorioRepository.deleteById(id);
    }
}
