# Estoque Master

## Executar localmente

O backend requer JDK 25 e Gradle instalado (o repositório não inclui Gradle Wrapper).
O perfil `local` usa H2 persistente em `backend/data/estoque-local`. A migração Flyway V3 será aplicada ao iniciar o backend e associa os registros atuais à empresa inicial sem apagar dados; não remova o arquivo do banco.

```powershell
cd backend
$env:ADMIN_EMAIL = "admin@localhost"
$env:ADMIN_PASSWORD = "<defina-uma-senha-local-com-12-ou-mais-caracteres>"
gradle bootRun --args='--spring.profiles.active=local'
```

O administrador é criado somente se ainda não houver usuários e as variáveis
`ADMIN_EMAIL` e `ADMIN_PASSWORD` estiverem configuradas. Não há senha ou chave JWT
padrão no repositório; no perfil `local`, a chave JWT é aleatória por processo.
O perfil local também inclui dados de demonstração; outros perfis não criam esses
produtos e categorias automaticamente.

Para executar com PostgreSQL local, inicie o banco:

```
cd backend
$env:POSTGRES_PASSWORD = "<defina-uma-senha-local-forte>"
docker compose up -d
```

Em um volume PostgreSQL já inicializado, `POSTGRES_PASSWORD` deve corresponder
à senha que já está cadastrada no banco; a variável do Compose não rotaciona
credenciais de volumes existentes.

Configure `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` e `JWT_SECRET` no ambiente do
backend. `JWT_SECRET` deve ter pelo menos 32 bytes e ser exclusivo do ambiente. Configure também `FRONTEND_ORIGINS` com origens autorizadas separadas por vírgulas; o padrão local inclui `http://localhost:5175`.
Em produção, o Hibernate valida o esquema (`ddl-auto=validate`) e o Flyway
aplica e valida as migrações versionadas. Bancos que já registram as migrações
V1 a V5 continuam a partir desse histórico. A V5 verifica as referências entre
empresas antes de criar as chaves compostas e interrompe a migração se encontrar
órfãos ou associações inconsistentes, sem alterar esses registros. Se um banco existente não tiver
`flyway_schema_history`, a inicialização falha de forma segura: verifique o
esquema e faça backup antes de executar um baseline operacional na versão que
corresponda exatamente ao estado do banco. Não habilite baseline automático em
produção. O perfil `local` mantém o H2 persistente e `ddl-auto=update`.

### Backend

```
cd backend
gradle bootRun
```

API em `http://localhost:8082`. Para executar os testes:

```powershell
gradle test
```

### Frontend (React + Vite)

```
cd frontend
npm install
npm run dev
```

Frontend em `http://localhost:5175`.

## Acesso

- O administrador pode cadastrar e desativar funcionários, redefinir senhas,
  limitar permissões operacionais, acompanhar auditoria, aprovar solicitações e
  atualizar a identidade do comércio e regras dos alertas.
- Funcionários consultam produtos e categorias, registram movimentações e vendas,
  acompanham suas atividades e solicitam alterações/exclusões.
- As configurações do comércio são exclusivas do ADMIN. O limite padrão de estoque
  só é aplicado quando o produto não define um estoque mínimo próprio; o alerta de
  validade pode ser configurado entre 0 e 365 dias (0 desativa o alerta).
- Custos e relatórios financeiros são retornados somente para contas ADMIN.
- O cadastro público cria uma empresa nova e um administrador. Há um limite de cinco cadastros por endereço IP a cada hora; funcionários são criados somente por administradores autenticados da própria empresa.
- Senhas são armazenadas com BCrypt. Contas desativadas deixam de autenticar
  imediatamente, inclusive com tokens ainda válidos.
- O resumo financeiro usa `GET /api/relatorios/financeiro?inicio=AAAA-MM-DD&fim=AAAA-MM-DD`:
  intervalo inválido ou parâmetros ausentes resultam em 400, token ausente/expirado
  em 401, e usuário sem cargo ADMIN em 403.
