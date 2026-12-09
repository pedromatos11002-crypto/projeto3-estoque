package com.senac.estoque.service;

import com.senac.estoque.model.Relatorio;
import com.senac.estoque.repository.RelatorioRepository;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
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

    public RelatorioService(RelatorioRepository relatorioRepository) {
        this.relatorioRepository = relatorioRepository;
    }

    public List<Relatorio> listarTodos() {
        return relatorioRepository.findAll(Sort.by(Sort.Direction.DESC, "dataGeracao"));
    }

    public Relatorio salvar(MultipartFile arquivo, String nome) throws IOException {
        if (arquivo == null || arquivo.isEmpty()) {
            throw new IllegalArgumentException("Selecione um arquivo PDF.");
        }
        if (arquivo.getSize() > MAX_PDF_BYTES) {
            throw new IllegalArgumentException("O arquivo excede o limite de 10 MB.");
        }

        validarExtensao(arquivo.getOriginalFilename());
        validarMimeType(arquivo.getContentType());
        byte[] conteudo = arquivo.getBytes();
        if (conteudo.length == 0 || conteudo.length > MAX_PDF_BYTES) {
            throw new IllegalArgumentException("O arquivo excede o limite de 10 MB ou estÃ¡ vazio.");
        }
        validarConteudoPdf(conteudo);

        Relatorio relatorio = new Relatorio();
        relatorio.setNome(nomeSeguroParaDownload(nome));
        relatorio.setDataGeracao(LocalDateTime.now());
        relatorio.setMimeType("application/pdf");
        relatorio.setTamanhoBytes((long) conteudo.length);
        relatorio.setConteudoPdf(conteudo);
        return relatorioRepository.save(relatorio);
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

    private void validarConteudoPdf(byte[] conteudo) {
        if (!comecaCom(conteudo, PDF_HEADER) || !contemEofNoFinal(conteudo)) {
            throw new IllegalArgumentException("O arquivo enviado nÃ£o Ã© um PDF vÃ¡lido ou estÃ¡ corrompido.");
        }
        try (PDDocument documento = Loader.loadPDF(conteudo)) {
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
