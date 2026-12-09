package com.senac.estoque.config;

import com.senac.estoque.model.Categoria;
import com.senac.estoque.model.Usuario;
import com.senac.estoque.model.Produto;
import com.senac.estoque.repository.CategoriaRepository;
import com.senac.estoque.repository.ProdutoRepository;
import com.senac.estoque.repository.EmpresaRepository;
import com.senac.estoque.model.Empresa;
import com.senac.estoque.security.TenantContext;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.core.env.Environment;

@Component
public class DataLoader implements CommandLineRunner {

    private final CategoriaRepository categoriaRepository;
    private final ProdutoRepository produtoRepository;
    private final com.senac.estoque.repository.UsuarioRepository usuarioRepository;
    private final org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder passwordEncoder;
    private final Environment environment;
    private final EmpresaRepository empresaRepository;

    public DataLoader(CategoriaRepository categoriaRepository, ProdutoRepository produtoRepository,
                      com.senac.estoque.repository.UsuarioRepository usuarioRepository,
                      org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder passwordEncoder,
                      Environment environment, EmpresaRepository empresaRepository) {
        this.categoriaRepository = categoriaRepository;
        this.produtoRepository = produtoRepository;
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
        this.environment = environment;
        this.empresaRepository = empresaRepository;
    }

    @Override
    public void run(String... args) {
        TenantContext.setBootstrapTenant();
        try {
            inicializar();
        } finally {
            TenantContext.clear();
        }
    }

    private void inicializar() {
        Empresa empresaInicial = empresaRepository.findById(1L)
                .orElseGet(() -> empresaRepository.save(new Empresa("Estoque Master")));
        boolean localProfile = environment.acceptsProfiles(org.springframework.core.env.Profiles.of("local"));
        if (localProfile && categoriaRepository.count() == 0) {
            Categoria c1 = categoriaRepository.save(new Categoria(null, "Informatica"));
            Categoria c2 = categoriaRepository.save(new Categoria(null, "Papelaria"));

            Produto p1 = new Produto();
            p1.setNome("Mouse sem fio");
            p1.setDescricao("Mouse otico USB");
            p1.setPrecoUnitario(45.90);
            p1.setQuantidadeEstoque(20);
            p1.setEstoqueMinimo(5);
            p1.setCategoriaId(c1.getId());
            produtoRepository.save(p1);

            Produto p2 = new Produto();
            p2.setNome("Caderno universitario");
            p2.setDescricao("200 folhas");
            p2.setPrecoUnitario(18.50);
            p2.setQuantidadeEstoque(4);
            p2.setEstoqueMinimo(10);
            p2.setCategoriaId(c2.getId());
            produtoRepository.save(p2);

            Produto p3 = new Produto();
            p3.setNome("Teclado mecanico");
            p3.setDescricao("ABNT2 RGB");
            p3.setPrecoUnitario(199.90);
            p3.setQuantidadeEstoque(8);
            p3.setEstoqueMinimo(8);
            p3.setCategoriaId(c1.getId());
            produtoRepository.save(p3);
        }

        // Bootstrap an administrator only when explicitly configured by the operator.
        if (usuarioRepository.count() == 0) {
            String adminEmail = environment.getProperty("ADMIN_EMAIL");
            String adminPassword = environment.getProperty("ADMIN_PASSWORD");
            String adminName = environment.getProperty("ADMIN_NAME");

            if (adminEmail == null || adminEmail.isBlank() || !adminEmail.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
                    || adminPassword == null || adminPassword.length() < 12) {
                throw new IllegalStateException(
                        "Configure ADMIN_EMAIL válido e ADMIN_PASSWORD com pelo menos 12 caracteres para criar o primeiro administrador.");
            }
            Usuario admin = new Usuario();
            admin.setNome(adminName == null || adminName.isBlank() ? "Administrador" : adminName.trim());
            admin.setEmail(adminEmail.trim().toLowerCase(java.util.Locale.ROOT));
            admin.setSenha(passwordEncoder.encode(adminPassword));
            admin.setPerfil("ADMIN");
            admin.setAtivo(true);
            admin.setEmpresa(empresaInicial);
            usuarioRepository.save(admin);
        }
    }
}
