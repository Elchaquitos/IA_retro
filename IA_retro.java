import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
/**
 * IA space - versión ampliada
 *  - Pantallas: menú, selección de nave, tienda, ranking, juego, pausa, nombre (al morir), game over
 *  - 3 naves distintas con skins detalladas y mejoras independientes por nave
 *  - Tienda de mejoras permanentes + botón para reiniciar todas las stats a 0
 *  - 5 tipos de disparo (simple, doble, triple, abanico, abanico + misiles)
 *  - 4 jefes inspirados en logos de IA (Claude gigante, Gemini óvalo + brazos macizos, ChatGPT sierra + ruleta, Grok fusionado)
 *  - Ranking por jugador guardado en ranking.txt y progreso en progreso.txt
 */
public class IA_retro extends JPanel implements ActionListener, KeyListener {
    private static final int WIDTH = 640;
    private static final int HEIGHT = 800;
    private static final String ARCHIVO_RANKING = "ranking.txt";
    private static final String ARCHIVO_PROGRESO = "progreso.txt";
    private static final Color ROJO = new Color(255, 92, 82);
    private static final Color TURQ = new Color(45, 212, 191);
    private static final Color AZUL = new Color(96, 165, 250);
    private static final Color AMARILLO = new Color(250, 204, 21);
    private static final Color NARANJA_CLAUDE = new Color(217, 119, 87);
    // ---------------------------------------------------------------- Datos
    private enum Estado { MENU, NOMBRE, SELECCION, TIENDA, JUGANDO, PAUSA, GAME_OVER, RANKING }
    private enum TipoNave {
        //        nombre       descripción              vel dano vidas cadencia color                      láser
        HALCON   ("HALCÓN",    "Equilibrada",            6,  1,  3,   15, new Color(235, 235, 245), ROJO),
        BASTION  ("BASTIÓN",   "Resistente y potente",   4,  2,  5,   20, AZUL,                     new Color(120, 190, 255)),
        RELAMPAGO("RELÁMPAGO", "Rápida y frágil",        9,  1,  2,    9, AMARILLO,                 new Color(120, 255, 140));
        final String nombre, descripcion;
        final int velocidad, dano, vidas, cadencia;
        final Color color, laser;
        TipoNave(String nombre, String descripcion, int velocidad, int dano, int vidas, int cadencia,
                 Color color, Color laser) {
            this.nombre = nombre; this.descripcion = descripcion; this.velocidad = velocidad;
            this.dano = dano; this.vidas = vidas; this.cadencia = cadencia;
            this.color = color; this.laser = laser;
        }
    }
    private static final String[] ARMAS = {"SIMPLE", "DOBLE", "TRIPLE", "ABANICO", "ABANICO+MISILES"};
    private static final String[] BOSS_NOMBRES = {"CLAUDE", "GEMINI", "CHATGPT", "GROK"};
    private static final String[] GEMINI_PLANES = {"PRO", "20$", "1M", "ULTRA", "API"};
    private static final String[] CHATGPT_TOKENS = {"TOK", "4o", "o3"};
    private static final String[] RULETA_OPCIONES = {"MUNICIÓN +", "VIDA +20%", "ESCOPETAS"};
    // Tienda: 0 = daño, 1 = vidas, 2 = mininaves, 3 = disparo inicial
    private static final String[] TIENDA_NOMBRES = {"DAÑO", "VIDAS EXTRA", "MININAVES", "DISPARO INICIAL"};
    private static final String[] TIENDA_DESC = {
            "+1 de daño en cada bala",
            "+1 vida al empezar la partida",
            "+1 mininave inicial y +1 máximo",
            "Empiezas con un disparo mejor"};
    private static final int[] NIVEL_MAX = {5, 5, 2, 2};
    private static final int[] COSTE_BASE = {600, 800, 1000, 700};
    private static final Rectangle BTN_RESET = new Rectangle(170, 605, 300, 42);
    // ---------------------------------------------------------------- Estado general
    private final Timer timer;
    private final Random rand = new Random();
    private Estado estado = Estado.MENU;
    private int tick = 0;
    private int menuSel = 0;
    private final String[] menuOpc = {"JUGAR", "TIENDA DE MEJORAS", "MEJORES PUNTUACIONES", "SALIR"};
    private int naveSel = 0;
    private TipoNave nave = TipoNave.HALCON;
    private final StringBuilder nombre = new StringBuilder();
    private String nombreUltimo = "";
    private int tiendaSel = 0;
    private String mensajeTienda = "";
    private int mensajeTicks = 0;
    // Progreso permanente (mejoras separadas para cada una de las 3 naves)
    private int creditos = 0;
    private final int[][] niveles = new int[3][4];
    // Partida
    private int score = 0;
    private int highScore = 0;
    private int wave = 1;
    private int ciclo = 1;
    private final int[] bossKills = new int[4];
    private int lives = 3;
    private int creditosPartida = 0;
    private int waveBannerTicks = 0;
    private String bannerTextoExtra = "";
    // Jugador
    private int playerX = WIDTH / 2;
    private int playerY = HEIGHT - 90;
    private boolean leftPressed = false, rightPressed = false, upPressed = false, downPressed = false;
    private boolean spacePressed = false, autoFire = false;
    private int weaponLevel = 1;
    private boolean hasShield = false;
    private int numMinis = 0;
    private int rapidFireTicks = 0;
    private int shootCooldown = 0;
    private int invulnerableTicks = 0;
    private int novaFlashTicks = 0;
    private int shakeTicks = 0;
    // Entidades
    private final List<Star> stars = new ArrayList<>();
    private final List<Bullet> playerBullets = new ArrayList<>();
    private final List<Bullet> enemyBullets = new ArrayList<>();
    private final List<Enemy> enemies = new ArrayList<>();
    private final List<PowerUp> powerUps = new ArrayList<>();
    private final List<Particle> particles = new ArrayList<>();
    private final List<Registro> ranking = new ArrayList<>();
    private Boss boss = null;
    private int formationDir = 1;
    // ---------------------------------------------------------------- Constructor
    public IA_retro() {
        setPreferredSize(new Dimension(WIDTH, HEIGHT));
        setBackground(Color.BLACK);
        setFocusable(true);
        addKeyListener(this);
        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                if (estado == Estado.TIENDA && BTN_RESET.contains(e.getPoint())) {
                    tiendaSel = 4;
                    reiniciarStats();
                }
            }
        });
        for (int i = 0; i < 90; i++) {
            stars.add(new Star(rand.nextInt(WIDTH), rand.nextInt(HEIGHT), 1 + rand.nextInt(3)));
        }
        cargarRanking();
        cargarProgreso();
        if (!ranking.isEmpty()) highScore = ranking.get(0).puntos;
        timer = new Timer(16, this);
        timer.start();
    }
    // ---------------------------------------------------------------- Ayudas de progreso
    private int dano() { return nave.dano + niveles[naveSel][0]; }
    private int armaBase() { return 1 + niveles[naveSel][3]; }
    private int maxMinis() { return 2 + niveles[naveSel][2]; }
    private int coste(int i) { return COSTE_BASE[i] * (niveles[naveSel][i] + 1); }
    private void addScore(int pts) {
        score += pts;
        int c = pts / 5;
        creditos += c;
        creditosPartida += c;
        if (score > highScore) highScore = score;
    }
    // ---------------------------------------------------------------- Ficheros
    private void cargarRanking() {
        Path p = Paths.get(ARCHIVO_RANKING);
        if (!Files.exists(p)) return;
        try {
            for (String l : Files.readAllLines(p)) {
                String[] s = l.split(";");
                if (s.length == 2) ranking.add(new Registro(s[0], Integer.parseInt(s[1].trim())));
            }
        } catch (IOException | NumberFormatException e) {
            // archivo dañado: se ignora
        }
        ranking.sort((a, b) -> Integer.compare(b.puntos, a.puntos));
    }
    private void guardarPuntuacion() {
        if (nombre.length() == 0 || score <= 0) return;
        String n = nombre.toString();
        boolean encontrado = false;
        for (Registro r : ranking) {
            if (r.nombre.equalsIgnoreCase(n)) {
                encontrado = true;
                if (score > r.puntos) r.puntos = score;
                break;
            }
        }
        if (!encontrado) ranking.add(new Registro(n, score));
        ranking.sort((a, b) -> Integer.compare(b.puntos, a.puntos));
        while (ranking.size() > 50) ranking.remove(ranking.size() - 1);
        nombreUltimo = n;
        List<String> lineas = new ArrayList<>();
        for (Registro r : ranking) lineas.add(r.nombre + ";" + r.puntos);
        try {
            Files.write(Paths.get(ARCHIVO_RANKING), lineas);
        } catch (IOException e) {
            // sin permisos de escritura: no pasa nada
        }
    }
    private void cargarProgreso() {
        Path p = Paths.get(ARCHIVO_PROGRESO);
        if (!Files.exists(p)) return;
        try {
            List<String> l = Files.readAllLines(p);
            if (l.isEmpty()) return;
            String[] s = l.get(0).split(";");
            if (s.length >= 15) {
                creditos = Math.max(0, Integer.parseInt(s[0].trim()));
                int idx = 1;
                for (int n = 0; n < 3; n++) {
                    for (int i = 0; i < 4; i++) {
                        niveles[n][i] = Math.max(0, Math.min(NIVEL_MAX[i], Integer.parseInt(s[idx++].trim())));
                    }
                }
                naveSel = Math.max(0, Math.min(2, Integer.parseInt(s[13].trim())));
                nave = TipoNave.values()[naveSel];
                nombre.append(s[14].trim());
            } else if (s.length >= 5) {
                creditos = Math.max(0, Integer.parseInt(s[0].trim()));
                if (s.length >= 6) {
                    naveSel = Math.max(0, Math.min(2, Integer.parseInt(s[5].trim())));
                    nave = TipoNave.values()[naveSel];
                }
                for (int i = 0; i < 4; i++) {
                    niveles[naveSel][i] = Math.max(0, Math.min(NIVEL_MAX[i], Integer.parseInt(s[i + 1].trim())));
                }
                if (s.length >= 7) {
                    nombre.append(s[6].trim());
                }
            }
        } catch (IOException | NumberFormatException e) {
            // archivo dañado: se ignora
        }
    }
    private void guardarProgreso() {
        StringBuilder sb = new StringBuilder();
        sb.append(creditos);
        for (int n = 0; n < 3; n++) {
            for (int i = 0; i < 4; i++) {
                sb.append(";").append(niveles[n][i]);
            }
        }
        sb.append(";").append(naveSel).append(";").append(nombre);
        try {
            Files.write(Paths.get(ARCHIVO_PROGRESO), java.util.Collections.singletonList(sb.toString()));
        } catch (IOException e) {
            // sin permisos de escritura: no pasa nada
        }
    }
    private void finalizarPartida() {
        guardarPuntuacion();
        guardarProgreso();
    }
    // ---------------------------------------------------------------- Partida
    private void startNewGame() {
        score = 0;
        wave = 1;
        ciclo = 1;
        for (int i = 0; i < bossKills.length; i++) bossKills[i] = 0;
        creditosPartida = 0;
        lives = nave.vidas + niveles[naveSel][1];
        weaponLevel = armaBase();
        hasShield = false;
        numMinis = niveles[naveSel][2];
        rapidFireTicks = 0;
        invulnerableTicks = 0;
        shootCooldown = 0;
        novaFlashTicks = 0;
        shakeTicks = 0;
        formationDir = 1;
        playerX = WIDTH / 2;
        playerY = HEIGHT - 90;
        playerBullets.clear();
        enemyBullets.clear();
        enemies.clear();
        powerUps.clear();
        particles.clear();
        boss = null;
        estado = Estado.JUGANDO;
        spawnWave(wave);
    }
    private void spawnWave(int waveNum) {
        enemies.clear();
        boss = null;
        waveBannerTicks = 95;
        bannerTextoExtra = (ciclo > 1) ? "CICLO " + ciclo : "";
        if (waveNum % 4 == 0) {
            int tipo = (waveNum / 4 - 1) % 4;
            int bossHp = (45 + waveNum * 8) + (ciclo - 1) * 35;
            if (tipo == 3) bossHp += 30;
            boss = new Boss(WIDTH / 2.0, 125, bossHp, tipo, 10 + waveNum * 2 + (ciclo - 1) * 6);
            return;
        }
        int rows = Math.min(5, 3 + waveNum / 3);
        int cols = 8;
        int startX = 95, startY = 95, gapX = 62, gapY = 48;
        int extra = waveNum / 7 + (ciclo - 1);
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                int type = (r == 0) ? 2 : (r == 1 ? 1 : 0);
                int hp = ((type == 2) ? 2 : 1) + extra;
                enemies.add(new Enemy(startX + c * gapX, startY + r * gapY, type, hp, rand.nextInt(28)));
            }
        }
    }
    @Override
    public void actionPerformed(ActionEvent e) {
        tick++;
        updateStars();
        if (mensajeTicks > 0) mensajeTicks--;
        if (novaFlashTicks > 0) novaFlashTicks--;
        if (shakeTicks > 0) shakeTicks--;
        if (estado == Estado.JUGANDO) updateGame();
        repaint();
    }
    private void updateStars() {
        for (Star s : stars) {
            s.y += s.speed;
            if (s.y > HEIGHT) {
                s.y = 0;
                s.x = rand.nextInt(WIDTH);
            }
        }
    }
    private void updateGame() {
        if (rapidFireTicks > 0) rapidFireTicks--;
        if (invulnerableTicks > 0) invulnerableTicks--;
        if (shootCooldown > 0) shootCooldown--;
        if (waveBannerTicks > 0) waveBannerTicks--;
        // Movimiento libre de la nave (4 direcciones)
        if (leftPressed) playerX -= nave.velocidad;
        if (rightPressed) playerX += nave.velocidad;
        if (upPressed) playerY -= nave.velocidad;
        if (downPressed) playerY += nave.velocidad;
        int margen = 28 + (numMinis > 0 ? 30 + 24 * ((numMinis - 1) / 2) : 0);
        playerX = Math.max(margen, Math.min(WIDTH - margen, playerX));
        playerY = Math.max(HEIGHT / 2 - 40, Math.min(HEIGHT - 86, playerY));
        // Disparo
        if ((spacePressed || autoFire) && shootCooldown == 0) {
            firePlayerWeapons();
            shootCooldown = (rapidFireTicks > 0) ? Math.max(4, nave.cadencia / 2) : nave.cadencia;
        }
        // Balas del jugador
        Iterator<Bullet> pbIt = playerBullets.iterator();
        while (pbIt.hasNext()) {
            Bullet b = pbIt.next();
            if (b.homing) guiarMisil(b);
            b.x += b.vx;
            b.y += b.vy;
            if (b.y < -20 || b.x < -20 || b.x > WIDTH + 20) pbIt.remove();
        }
        // Balas enemigas
        Iterator<Bullet> ebIt = enemyBullets.iterator();
        while (ebIt.hasNext()) {
            Bullet b = ebIt.next();
            b.x += b.vx;
            b.y += b.vy;
            if (b.y > HEIGHT + 20 || b.y < -40 || b.x < -40 || b.x > WIDTH + 40) {
                ebIt.remove();
                continue;
            }
            if (invulnerableTicks == 0 && Math.abs(b.x - playerX) < 18 && Math.abs(b.y - playerY) < 18) {
                ebIt.remove();
                damagePlayer();
                if (estado != Estado.JUGANDO) return;
            }
        }
        // Enemigos
        boolean hitEdge = false;
        boolean puedeAtacar = (waveBannerTicks == 0);
        int maxBalasEnemigas = 5 + wave + (ciclo - 1) * 3;
        int rangoDisparo = Math.max(420, 2300 - wave * 85 - (ciclo - 1) * 180);
        for (Enemy en : enemies) {
            if (!en.diving) {
                en.x += formationDir * (1.0 + wave * 0.08 + (ciclo - 1) * 0.25);
                if (en.x < 35 || en.x > WIDTH - 35) hitEdge = true;
                if (puedeAtacar && rand.nextInt(1900) < 1 + wave / 2) {
                    en.diving = true;
                    en.diveVx = (playerX - en.x) / 72.0;
                    en.diveVy = 3.4 + wave * 0.16;
                }
            } else {
                en.x += en.diveVx;
                en.y += en.diveVy;
                if (en.y > HEIGHT + 30) {
                    en.y = -30;
                    en.x = 60 + rand.nextInt(WIDTH - 120);
                    en.diving = false;
                }
                if (invulnerableTicks == 0 && Math.abs(en.x - playerX) < 24 && Math.abs(en.y - playerY) < 24) {
                    en.hp = 0;
                    damagePlayer();
                    if (estado != Estado.JUGANDO) return;
                }
            }
            if (puedeAtacar && enemyBullets.size() < maxBalasEnemigas && rand.nextInt(rangoDisparo) < 2 + wave) {
                double velBala = 4.3 + Math.min(3.5, wave * 0.15);
                Color cb = en.claudeBot ? NARANJA_CLAUDE : Color.ORANGE;
                enemyBullets.add(new Bullet(en.x, en.y + 12, 0, velBala, cb, 1));
            }
        }
        if (hitEdge) {
            formationDir *= -1;
            for (Enemy en : enemies) {
                if (!en.diving) en.y += 10;
            }
        }
        // Jefe
        if (waveBannerTicks < 30) {
            updateBoss();
        }
        if (estado != Estado.JUGANDO) return;
        // Balas del jugador contra enemigos y jefe
        pbIt = playerBullets.iterator();
        while (pbIt.hasNext()) {
            Bullet b = pbIt.next();
            boolean hit = false;
            if (boss != null && bossHit(b)) hit = true;
            if (!hit) {
                for (Enemy en : enemies) {
                    if (en.hp <= 0) continue;
                    if (Math.abs(b.x - en.x) < 18 && Math.abs(b.y - en.y) < 16) {
                        en.hp -= b.dmg;
                        hit = true;
                        spawnExplosion(b.x, b.y, Color.CYAN, 5);
                        if (en.hp <= 0) {
                            addScore((en.type == 2) ? 250 : (en.type == 1 ? 150 : 100));
                            spawnExplosion(en.x, en.y, en.getColor(), 14);
                            maybeDropPowerUp(en.x, en.y);
                        }
                        break;
                    }
                }
            }
            if (hit) pbIt.remove();
        }
        enemies.removeIf(en -> en.hp <= 0);
        // Power-ups
        Iterator<PowerUp> puIt = powerUps.iterator();
        while (puIt.hasNext()) {
            PowerUp p = puIt.next();
            p.y += 2.3;
            if (p.y > HEIGHT + 20) {
                puIt.remove();
                continue;
            }
            if (Math.abs(p.x - playerX) < 26 && Math.abs(p.y - playerY) < 24) {
                applyPowerUp(p.kind);
                spawnExplosion(p.x, p.y, Color.GREEN, 10);
                puIt.remove();
            }
        }
        // Partículas
        Iterator<Particle> ptIt = particles.iterator();
        while (ptIt.hasNext()) {
            Particle pt = ptIt.next();
            pt.x += pt.vx;
            pt.y += pt.vy;
            pt.life--;
            if (pt.life <= 0) ptIt.remove();
        }
        // Siguiente oleada
        if (enemies.isEmpty() && boss == null) {
            addScore(150 * wave);
            wave++;
            spawnWave(wave);
        }
    }
    // ---------------------------------------------------------------- Jefes
    private void elegirZonaGemini(Boss b) {
        b.zonaW = WIDTH / 3;
        int prefSide = (playerX < WIDTH / 3) ? -1 : ((playerX < 2 * WIDTH / 3) ? 0 : 1);
        if (prefSide == b.lastArmSide) {
            int[] otros = (prefSide == -1) ? new int[]{0, 1} : ((prefSide == 0) ? new int[]{-1, 1} : new int[]{-1, 0});
            b.armSide = otros[rand.nextInt(2)];
        } else {
            b.armSide = prefSide;
        }
        b.lastArmSide = b.armSide;
        b.zonaX = (b.armSide == -1) ? (WIDTH / 6) : ((b.armSide == 0) ? (WIDTH / 2) : (WIDTH - WIDTH / 6));
        b.armY = b.y + 135;
    }
    private void updateBoss() {
        if (boss == null) return;
        Boss b = boss;
        if (b.hp <= 0) {
            killBoss();
            return;
        }
        boolean furia = b.hp <= b.maxHp / 2;
        switch (b.tipo) {
            case 0: { // CLAUDE gigante (su láser central quita 2 vidas)
                if (b.fase == 0) {
                    moverBossH(b, furia);
                    b.cd--;
                    if (b.cd <= 0) {
                        int fan = furia ? 2 : 1;
                        for (int k = -fan; k <= fan; k++) {
                            enemyBullets.add(new Bullet(b.x, b.y + 38, k * 1.5, 4.8 + (ciclo - 1) * 0.5,
                                    NARANJA_CLAUDE, 1));
                        }
                        b.cd = Math.max(30, (furia ? 48 : 64) - (ciclo - 1) * 5);
                    }
                    b.subTimer++;
                    int intervaloOla = furia ? 125 : 175;
                    if (b.subTimer >= intervaloOla && enemies.size() < 12) {
                        b.subTimer = 0;
                        int cant = furia ? 6 : 5;
                        for (int i = 0; i < cant; i++) {
                            double rx = 70 + i * ((WIDTH - 140.0) / (cant - 1));
                            double ry = b.y + 48 + (i % 2) * 24;
                            Enemy bot = new Enemy(rx, ry, 0, 1 + (ciclo - 1), rand.nextInt(28));
                            bot.claudeBot = true;
                            enemies.add(bot);
                            spawnExplosion(rx, ry, NARANJA_CLAUDE, 6);
                        }
                    }
                    b.timer++;
                    if (b.timer >= (furia ? 160 : 230)) {
                        b.fase = 1;
                        b.timer = 0;
                    }
                } else if (b.fase == 1) {
                    b.x += (WIDTH / 2.0 - b.x) * 0.1;
                    b.timer++;
                    if (b.timer >= 55) {
                        b.x = WIDTH / 2.0;
                        b.fase = 2;
                        b.timer = 0;
                        shakeTicks = 12;
                    }
                } else {
                    b.timer++;
                    if (b.timer % 4 == 0) shakeTicks = 4;
                    if (invulnerableTicks == 0 && Math.abs(playerX - WIDTH / 2.0) < 76) {
                        damagePlayer(2);
                        if (estado != Estado.JUGANDO) return;
                    }
                    if (b.timer >= 65) {
                        b.fase = 0;
                        b.timer = 0;
                        b.cd = 35;
                    }
                }
                break;
            }
            case 1: { // GEMINI: óvalo + estrella + brazos macizos acorazados (izq / centro / der sin repetir)
                if (b.fase == 0) {
                    moverBossH(b, furia);
                    b.timer++;
                    if (b.timer >= (furia ? 80 : 115)) {
                        b.fase = 1;
                        b.timer = 0;
                        elegirZonaGemini(b);
                    }
                } else if (b.fase == 1) {
                    b.x += (WIDTH / 2.0 - b.x) * 0.1;
                    b.timer++;
                    int espera = Math.max(34, 52 - bossKills[1] * 3);
                    if (b.timer >= espera) {
                        b.x = WIDTH / 2.0;
                        b.fase = 2;
                        b.timer = 0;
                        b.cd = 0;
                    }
                } else {
                    b.timer++;
                    if (b.timer < 24) {
                        b.armY = Math.min(HEIGHT - 78, b.armY + 34 + bossKills[1] * 3);
                        if (b.armY >= HEIGHT - 82 && b.timer < 18) shakeTicks = 7;
                    } else if (b.timer >= 34) {
                        b.armY = Math.max(b.y + 135, b.armY - 28);
                    }
                    if (b.armY > playerY - 85 && invulnerableTicks == 0
                            && Math.abs(playerX - b.zonaX) < b.zonaW / 2 - 4) {
                        damagePlayer();
                        if (estado != Estado.JUGANDO) return;
                    }
                    b.cd--;
                    if (b.cd <= 0 && b.timer < 26) {
                        double vel = 5.8 + bossKills[1] * 1.1 + (ciclo - 1) * 0.7;
                        for (int k = -1; k <= 1; k++) {
                            String plan = GEMINI_PLANES[rand.nextInt(GEMINI_PLANES.length)];
                            Bullet shot = new Bullet(b.zonaX + k * 55, b.armY, k * 1.4, vel,
                                    new Color(110, 130, 255), 1);
                            shot.label = plan;
                            enemyBullets.add(shot);
                        }
                        b.cd = 10;
                    }
                    if (b.timer >= 48) {
                        b.fase = 0;
                        b.timer = 0;
                    }
                }
                break;
            }
            case 2: { // CHATGPT: mucha munición + ruleta vistosa cuando está recargando
                moverBossH(b, furia);
                if (b.buffBannerTicks > 0) b.buffBannerTicks--;
                if (b.shotgunTicks > 0) b.shotgunTicks--;

                if (b.reloadTicks > 0) {
                    b.ang += 0.02;
                    b.reloadTicks--;
                    if (b.rouletteSpinTicks > 0) b.rouletteSpinTicks--;
                    if (tick % 5 == 0) {
                        spawnMoneyEffect(b.x - 52, b.y + 8);
                        spawnMoneyEffect(b.x + 52, b.y + 8);
                    }
                    if (b.reloadTicks == 0) {
                        b.ammo = b.maxAmmo;
                        if (b.rouletteChoice == 0) { // Munición extra
                            b.ammo = b.maxAmmo + 60;
                            b.buffText = "RULETA: ¡MUNICIÓN +!";
                        } else if (b.rouletteChoice == 1) { // Vida +20%
                            int heal = Math.max(12, b.maxHp / 5);
                            b.hp = Math.min(b.maxHp, b.hp + heal);
                            b.buffText = "RULETA: ¡VIDA +" + heal + "!";
                            spawnExplosion(b.x, b.y, new Color(74, 222, 128), 22);
                        } else { // Escopetas una detrás de otra
                            b.shotgunTicks = 480;
                            b.buffText = "RULETA: ¡ESCOPETAS!";
                            spawnExplosion(b.x - 52, b.y + 8, AMARILLO, 14);
                            spawnExplosion(b.x + 52, b.y + 8, AMARILLO, 14);
                        }
                        b.buffBannerTicks = 120;
                        b.cd = 16;
                    }
                    break;
                }

                if (b.shotgunTicks > 0) {
                    b.ang += furia ? 0.54 : 0.42;
                    b.cd--;
                    if (b.cd <= 0 && b.ammo > 0) {
                        double gunX = (b.shotgunSide == 0) ? (b.x - 52) : (b.x + 52);
                        double gunY = b.y + 18;
                        for (int k = -3; k <= 3; k++) {
                            double vx = k * 1.15 + (rand.nextDouble() - 0.5) * 0.45;
                            double vy = 4.9 + Math.abs(k) * 0.15 + rand.nextDouble() * 0.7 + (ciclo - 1) * 0.5;
                            Bullet pellet = new Bullet(gunX, gunY, vx, vy,
                                    (k % 2 == 0) ? new Color(52, 211, 153) : AMARILLO, 1);
                            enemyBullets.add(pellet);
                        }
                        spawnExplosion(gunX, gunY, AMARILLO, 5);
                        b.shotgunSide = 1 - b.shotgunSide;
                        b.ammo -= 3;
                        b.cd = furia ? 11 : 14;
                        if (b.ammo <= 0) {
                            b.reloadTicks = 115;
                            b.rouletteSpinTicks = 115;
                            b.rouletteChoice = rand.nextInt(3);
                        }
                    }
                } else {
                    b.ang += furia ? 0.48 : 0.36;
                    b.cd--;
                    if (b.cd <= 0 && b.ammo > 0) {
                        double vel = 5.4 + (ciclo - 1) * 0.6;
                        double spreadL = (rand.nextDouble() - 0.5) * 1.4;
                        double spreadR = (rand.nextDouble() - 0.5) * 1.4;
                        Bullet bl = new Bullet(b.x - 52, b.y + 18, spreadL, vel, new Color(16, 163, 127), 1);
                        Bullet br = new Bullet(b.x + 52, b.y + 18, spreadR, vel, new Color(16, 163, 127), 1);
                        bl.label = CHATGPT_TOKENS[rand.nextInt(CHATGPT_TOKENS.length)];
                        br.label = CHATGPT_TOKENS[rand.nextInt(CHATGPT_TOKENS.length)];
                        enemyBullets.add(bl);
                        enemyBullets.add(br);
                        b.ammo -= 2;
                        b.cd = furia ? 3 : 4;
                        if (b.ammo <= 0) {
                            b.reloadTicks = 115;
                            b.rouletteSpinTicks = 115;
                            b.rouletteChoice = rand.nextInt(3);
                        }
                    }
                }
                break;
            }
            default: { // GROK fusionado (brazos macizos de Gemini sin repetir + láser de Claude quita 2 vidas)
                if (b.reloadTicks > 0) {
                    b.reloadTicks--;
                    if (tick % 5 == 0) {
                        spawnMoneyEffect(b.x - 62, b.y + 14);
                        spawnMoneyEffect(b.x + 62, b.y + 14);
                    }
                    if (b.reloadTicks == 0) b.ammo = b.maxAmmo;
                }
                b.subTimer++;
                if (b.subTimer >= (furia ? 140 : 200) && enemies.size() < 10) {
                    b.subTimer = 0;
                    int cant = furia ? 5 : 4;
                    for (int i = 0; i < cant; i++) {
                        double rx = 80 + i * ((WIDTH - 160.0) / (cant - 1));
                        Enemy bot = new Enemy(rx, b.y + 44, 0, 1 + (ciclo - 1), rand.nextInt(28));
                        bot.claudeBot = true;
                        enemies.add(bot);
                        spawnExplosion(rx, b.y + 44, NARANJA_CLAUDE, 5);
                    }
                }
                if (b.fase == 0) {
                    moverBossH(b, furia);
                    b.cd--;
                    if (b.cd <= 0 && b.reloadTicks == 0 && b.ammo > 0) {
                        double vel = 5.6 + bossKills[3] * 0.9 + (ciclo - 1) * 0.7;
                        if (b.turretL > 0) dispararTokenSpread(b.x - 62, b.y + 28, vel, TURQ,
                                CHATGPT_TOKENS[rand.nextInt(CHATGPT_TOKENS.length)]);
                        if (b.turretR > 0) dispararTokenSpread(b.x + 62, b.y + 28, vel, TURQ,
                                CHATGPT_TOKENS[rand.nextInt(CHATGPT_TOKENS.length)]);
                        b.ammo -= 2;
                        if (b.ammo <= 0) b.reloadTicks = 95;
                        b.cd = furia ? 4 : 5;
                    }
                    b.timer++;
                    if (b.timer >= (furia ? 130 : 175)) {
                        b.timer = 0;
                        if (b.nextSpecial == 0) {
                            b.fase = 1;
                            b.nextSpecial = 1;
                        } else {
                            b.fase = 3;
                            elegirZonaGemini(b);
                            b.nextSpecial = 0;
                        }
                    }
                } else if (b.fase == 1) {
                    b.x += (WIDTH / 2.0 - b.x) * 0.1;
                    b.timer++;
                    if (b.timer >= 50) {
                        b.x = WIDTH / 2.0;
                        b.fase = 2;
                        b.timer = 0;
                        shakeTicks = 12;
                    }
                } else if (b.fase == 2) {
                    b.timer++;
                    if (b.timer % 4 == 0) shakeTicks = 4;
                    if (invulnerableTicks == 0 && Math.abs(playerX - WIDTH / 2.0) < 76) {
                        damagePlayer(2);
                        if (estado != Estado.JUGANDO) return;
                    }
                    if (b.timer >= 60) {
                        b.fase = 0;
                        b.timer = 0;
                    }
                } else if (b.fase == 3) {
                    b.x += (WIDTH / 2.0 - b.x) * 0.1;
                    b.timer++;
                    if (b.timer >= 48) {
                        b.x = WIDTH / 2.0;
                        b.fase = 4;
                        b.timer = 0;
                        b.cd = 0;
                    }
                } else {
                    b.timer++;
                    if (b.timer < 24) {
                        b.armY = Math.min(HEIGHT - 78, b.armY + 34 + bossKills[3] * 2);
                        if (b.armY >= HEIGHT - 82 && b.timer < 18) shakeTicks = 7;
                    } else if (b.timer >= 34) {
                        b.armY = Math.max(b.y + 135, b.armY - 28);
                    }
                    if (b.armY > playerY - 85 && invulnerableTicks == 0
                            && Math.abs(playerX - b.zonaX) < b.zonaW / 2 - 4) {
                        damagePlayer();
                        if (estado != Estado.JUGANDO) return;
                    }
                    b.cd--;
                    if (b.cd <= 0 && b.timer < 26) {
                        double vel = 6.0 + bossKills[3] * 1.0 + (ciclo - 1) * 0.7;
                        for (int k = -1; k <= 1; k++) {
                            String plan = GEMINI_PLANES[rand.nextInt(GEMINI_PLANES.length)];
                            Bullet shot = new Bullet(b.zonaX + k * 55, b.armY, k * 1.5, vel,
                                    new Color(160, 130, 255), 1);
                            shot.label = plan;
                            enemyBullets.add(shot);
                        }
                        b.cd = 10;
                    }
                    if (b.timer >= 48) {
                        b.fase = 0;
                        b.timer = 0;
                    }
                }
                break;
            }
        }
    }
    private void moverBossH(Boss b, boolean furia) {
        b.x += b.vx * (furia ? 1.3 : 1.0);
        if (b.x < 70 || b.x > WIDTH - 70) {
            b.vx *= -1;
            b.x = Math.max(70, Math.min(WIDTH - 70, b.x));
        }
    }
    private void dispararTokenSpread(double x, double y, double vel, Color c, String texto) {
        double spread = (rand.nextDouble() - 0.5) * 1.6;
        Bullet b = new Bullet(x, y, spread, vel, c, 1);
        b.label = texto;
        enemyBullets.add(b);
    }
    private void spawnMoneyEffect(double x, double y) {
        String[] dinero = {"$", "$$", "$"};
        for (int i = 0; i < 2; i++) {
            double vx = (rand.nextDouble() - 0.5) * 2.4;
            double vy = -1.5 - rand.nextDouble() * 1.8;
            Color c = rand.nextBoolean() ? new Color(74, 222, 128) : AMARILLO;
            Particle p = new Particle(x, y, vx, vy, c, 28 + rand.nextInt(15));
            p.label = dinero[rand.nextInt(dinero.length)];
            particles.add(p);
        }
    }
    private boolean bossHit(Bullet b) {
        Boss bs = boss;
        if (bs.tipo == 3) {
            if (bs.turretL > 0 && Math.abs(b.x - (bs.x - 62)) < 16 && Math.abs(b.y - (bs.y + 14)) < 16) {
                bs.turretL -= b.dmg;
                spawnExplosion(b.x, b.y, Color.CYAN, 5);
                if (bs.turretL <= 0) {
                    spawnExplosion(bs.x - 62, bs.y + 14, Color.ORANGE, 30);
                    addScore(300);
                    shakeTicks = 12;
                }
                return true;
            }
            if (bs.turretR > 0 && Math.abs(b.x - (bs.x + 62)) < 16 && Math.abs(b.y - (bs.y + 14)) < 16) {
                bs.turretR -= b.dmg;
                spawnExplosion(b.x, b.y, Color.CYAN, 5);
                if (bs.turretR <= 0) {
                    spawnExplosion(bs.x + 62, bs.y + 14, Color.ORANGE, 30);
                    addScore(300);
                    shakeTicks = 12;
                }
                return true;
            }
        }
        int hitW = (bs.tipo == 0) ? 62 : (bs.tipo == 1 ? 68 : 48);
        int hitH = (bs.tipo == 0) ? 40 : 34;
        if (Math.abs(b.x - bs.x) < hitW && Math.abs(b.y - bs.y) < hitH) {
            if (bs.tipo == 3 && (bs.turretL > 0 || bs.turretR > 0)) {
                spawnExplosion(b.x, b.y, Color.GRAY, 3);
                return true;
            }
            bs.hp -= b.dmg;
            spawnExplosion(b.x, b.y, Color.CYAN, 6);
            if (bs.hp <= 0) killBoss();
            return true;
        }
        return false;
    }
    private void killBoss() {
        if (boss == null) return;
        int tipo = boss.tipo;
        bossKills[tipo]++;
        addScore(1500 + wave * 120);
        if (tipo == 3) {
            spawnExplosion(boss.x, boss.y, Color.WHITE, 40);
            spawnExplosion(boss.x - 30, boss.y - 15, ROJO, 35);
            spawnExplosion(boss.x + 30, boss.y + 15, TURQ, 35);
            spawnExplosion(boss.x, boss.y, AMARILLO, 35);
            enemyBullets.clear();
            novaFlashTicks = 20;
            shakeTicks = 45;
            ciclo++;
        } else {
            spawnExplosion(boss.x, boss.y, ROJO, 45);
            shakeTicks = 30;
        }
        powerUps.add(new PowerUp(boss.x, boss.y, rand.nextBoolean() ? "D" : "S"));
        boss = null;
    }
    // ---------------------------------------------------------------- Armas y mejoras
    private void firePlayerWeapons() {
        Color c = (rapidFireTicks > 0) ? TURQ : nave.laser;
        int d = dano();
        switch (weaponLevel) {
            case 1:
                playerBullets.add(new Bullet(playerX, playerY - 18, 0, -10, c, d));
                break;
            case 2:
                playerBullets.add(new Bullet(playerX - 10, playerY - 14, 0, -10, c, d));
                playerBullets.add(new Bullet(playerX + 10, playerY - 14, 0, -10, c, d));
                break;
            case 3:
                playerBullets.add(new Bullet(playerX, playerY - 18, 0, -11, c, d));
                playerBullets.add(new Bullet(playerX - 10, playerY - 14, -2.2, -10, c, d));
                playerBullets.add(new Bullet(playerX + 10, playerY - 14, 2.2, -10, c, d));
                break;
            default:
                for (int k = -2; k <= 2; k++) {
                    playerBullets.add(new Bullet(playerX + k * 5, playerY - 16, k * 2.0, -10, c, d));
                }
                if (weaponLevel >= 5) {
                    Bullet m1 = new Bullet(playerX - 16, playerY - 8, -1.5, -7, Color.ORANGE, d + 1);
                    Bullet m2 = new Bullet(playerX + 16, playerY - 8, 1.5, -7, Color.ORANGE, d + 1);
                    m1.homing = true;
                    m2.homing = true;
                    playerBullets.add(m1);
                    playerBullets.add(m2);
                }
                break;
        }
        for (int i = 0; i < numMinis; i++) {
            playerBullets.add(new Bullet(miniX(i), playerY - 8, 0, -10, AMARILLO, Math.max(1, d / 2)));
        }
    }
    private int miniX(int i) {
        int lado = (i % 2 == 0) ? -1 : 1;
        return playerX + lado * (30 + 24 * (i / 2));
    }
    private void guiarMisil(Bullet b) {
        double tx = Double.NaN;
        double mejor = 1e9;
        for (Enemy en : enemies) {
            double d = Math.hypot(en.x - b.x, en.y - b.y);
            if (en.y < b.y && d < mejor) {
                mejor = d;
                tx = en.x;
            }
        }
        if (boss != null) {
            double d = Math.hypot(boss.x - b.x, boss.y - b.y);
            if (boss.y < b.y && d < mejor) {
                mejor = d;
                tx = boss.x;
            }
        }
        if (!Double.isNaN(tx)) {
            b.vx += Math.max(-0.4, Math.min(0.4, (tx - b.x) * 0.03));
            b.vx = Math.max(-5, Math.min(5, b.vx));
        }
    }
    private void maybeDropPowerUp(double x, double y) {
        if (powerUps.size() >= 2) return;
        if (rand.nextInt(100) < 6) {
            String[] kinds = {"D", "R", "S", "W", "N"};
            powerUps.add(new PowerUp(x, y, kinds[rand.nextInt(kinds.length)]));
        }
    }
    private void applyPowerUp(String kind) {
        addScore(100);
        switch (kind) {
            case "D":
                weaponLevel = Math.min(5, weaponLevel + 1);
                break;
            case "R":
                rapidFireTicks = 600;
                break;
            case "S":
                hasShield = true;
                break;
            case "W":
                numMinis = Math.min(maxMinis(), numMinis + 1);
                break;
            case "N":
                novaFlashTicks = 12;
                shakeTicks = 18;
                for (Enemy en : enemies) {
                    if (en.hp > 0) {
                        en.hp = 0;
                        addScore(80);
                        spawnExplosion(en.x, en.y, Color.WHITE, 10);
                    }
                }
                if (boss != null) boss.hp -= 15;
                enemyBullets.clear();
                break;
            default:
                break;
        }
    }
    private void damagePlayer() {
        damagePlayer(1);
    }
    private void damagePlayer(int dmgVidas) {
        shakeTicks = 14;
        if (hasShield) {
            hasShield = false;
            invulnerableTicks = 60;
            spawnExplosion(playerX, playerY, Color.CYAN, 18);
            return;
        }
        if (numMinis > 0) {
            numMinis--;
            invulnerableTicks = 60;
            spawnExplosion(playerX, playerY, AMARILLO, 18);
            return;
        }
        lives = Math.max(0, lives - dmgVidas);
        weaponLevel = Math.max(armaBase(), weaponLevel - 1);
        invulnerableTicks = 90;
        spawnExplosion(playerX, playerY, Color.RED, 28);
        if (lives <= 0) {
            guardarProgreso();
            estado = Estado.NOMBRE;
        }
    }
    private void spawnExplosion(double x, double y, Color color, int count) {
        for (int i = 0; i < count; i++) {
            double angle = rand.nextDouble() * Math.PI * 2;
            double speed = 1 + rand.nextDouble() * 4;
            particles.add(new Particle(x, y, Math.cos(angle) * speed, Math.sin(angle) * speed, color,
                    20 + rand.nextInt(20)));
        }
    }
    // ---------------------------------------------------------------- Tienda
    private void comprar() {
        int i = tiendaSel;
        if (i == 4) {
            reiniciarStats();
            return;
        }
        if (niveles[naveSel][i] >= NIVEL_MAX[i]) {
            mostrarMensaje("YA ESTÁ AL MÁXIMO");
            return;
        }
        int c = coste(i);
        if (creditos < c) {
            mostrarMensaje("CRÉDITOS INSUFICIENTES");
            return;
        }
        creditos -= c;
        niveles[naveSel][i]++;
        guardarProgreso();
        mostrarMensaje("¡MEJORA COMPRADA PARA " + nave.nombre + "!");
    }
    private void reiniciarStats() {
        creditos = 0;
        for (int n = 0; n < 3; n++) {
            for (int i = 0; i < 4; i++) {
                niveles[n][i] = 0;
            }
        }
        guardarProgreso();
        mostrarMensaje("¡TODAS LAS STATS REINICIADAS A 0!");
    }
    private void mostrarMensaje(String m) {
        mensajeTienda = m;
        mensajeTicks = 120;
    }
    // ================================================================ DIBUJO
    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        dibujarFondo(g2);
        switch (estado) {
            case MENU: dibujarMenu(g2); break;
            case NOMBRE: dibujarNombre(g2); break;
            case SELECCION: dibujarSeleccion(g2); break;
            case TIENDA: dibujarTienda(g2); break;
            case RANKING: dibujarRanking(g2); break;
            default: dibujarJuego(g2); break;
        }
    }
    private void dibujarFondo(Graphics2D g2) {
        g2.setPaint(new GradientPaint(0, 0, new Color(6, 8, 28), 0, HEIGHT, new Color(0, 0, 0)));
        g2.fillRect(0, 0, WIDTH, HEIGHT);
        float[] fr = {0f, 1f};
        g2.setPaint(new RadialGradientPaint(120, 220, 260, fr,
                new Color[]{new Color(110, 40, 190, 70), new Color(0, 0, 0, 0)}));
        g2.fillRect(0, 0, WIDTH, HEIGHT);
        g2.setPaint(new RadialGradientPaint(520, 560, 280, fr,
                new Color[]{new Color(20, 130, 170, 60), new Color(0, 0, 0, 0)}));
        g2.fillRect(0, 0, WIDTH, HEIGHT);
        g2.setPaint(null);
        for (Star s : stars) {
            g2.setColor(s.speed == 3 ? Color.WHITE : (s.speed == 2 ? Color.LIGHT_GRAY : Color.DARK_GRAY));
            g2.fillRect(s.x, s.y, s.speed, s.speed);
        }
    }
    // ---------------------------------------------------------------- Pantallas de menú
    private void dibujarMenu(Graphics2D g2) {
        drawCentered(g2, "IA space", 155, new Font("Monospaced", Font.BOLD, 64), ROJO);
        drawCentered(g2, "ya te dejaron sin trabajo", 195, new Font("Monospaced", Font.PLAIN, 16), TURQ);
        int bob = (int) (Math.sin(tick * 0.06) * 8);
        TipoNave t = TipoNave.values()[naveSel];
        drawShip(g2, WIDTH / 2, 305 + bob, 1.8, t, t.color);
        for (int i = 0; i < menuOpc.length; i++) {
            boolean sel = (i == menuSel);
            String txt = sel ? "> " + menuOpc[i] + " <" : menuOpc[i];
            drawCentered(g2, txt, 440 + i * 48, new Font("Monospaced", Font.BOLD, 24),
                    sel ? Color.WHITE : Color.LIGHT_GRAY);
        }
        drawCentered(g2, "CRÉDITOS: " + creditos + "     RÉCORD: " + highScore, HEIGHT - 95,
                new Font("Monospaced", Font.BOLD, 15), AMARILLO);
        drawCentered(g2, "↑ ↓ mover    ENTER elegir", HEIGHT - 65, new Font("Monospaced", Font.PLAIN, 13),
                Color.LIGHT_GRAY);
        drawCentered(g2, "D arma  R rápido  S escudo  W mininave  N nova", HEIGHT - 40,
                new Font("Monospaced", Font.PLAIN, 12), Color.GRAY);
    }
    private void dibujarNombre(Graphics2D g2) {
        dibujarPanel(g2, 60, 210, WIDTH - 120, 340, TURQ);
        drawCentered(g2, "NAVE DESTRUIDA", 265, new Font("Monospaced", Font.BOLD, 30), ROJO);
        drawCentered(g2, "PUNTOS: " + score + "   CRÉDITOS: +" + creditosPartida, 300,
                new Font("Monospaced", Font.BOLD, 16), AMARILLO);
        drawCentered(g2, "ESCRIBE TU NOMBRE PARA GUARDAR", 340, new Font("Monospaced", Font.BOLD, 18), Color.WHITE);
        g2.setColor(new Color(0, 0, 0, 160));
        g2.fillRect(190, 365, 260, 50);
        g2.setColor(Color.WHITE);
        g2.drawRect(190, 365, 260, 50);
        String cursor = ((tick / 25) % 2 == 0) ? "_" : " ";
        drawCentered(g2, nombre.toString() + cursor, 401, new Font("Monospaced", Font.BOLD, 28), Color.WHITE);
        drawCentered(g2, "Letras y números (máx. 10)", 448, new Font("Monospaced", Font.PLAIN, 13), Color.LIGHT_GRAY);
        drawCentered(g2, "ENTER guardar puntaje    ESC omitir", 495, new Font("Monospaced", Font.PLAIN, 13),
                Color.LIGHT_GRAY);
    }
    private void dibujarSeleccion(Graphics2D g2) {
        drawCentered(g2, "ELIGE TU NAVE", 80, new Font("Monospaced", Font.BOLD, 34), ROJO);
        TipoNave[] naves = TipoNave.values();
        for (int i = 0; i < naves.length; i++) {
            TipoNave t = naves[i];
            int x = 30 + i * 200;
            int y = 130;
            boolean sel = (i == naveSel);
            dibujarPanel(g2, x, y, 180, 490, sel ? TURQ : new Color(90, 100, 130));
            int bob = sel ? (int) (Math.sin(tick * 0.08) * 6) : 0;
            drawShip(g2, x + 90, y + 105 + bob, 2.2, t, t.color);
            g2.setFont(new Font("Monospaced", Font.BOLD, 18));
            g2.setColor(sel ? Color.WHITE : Color.LIGHT_GRAY);
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(t.nombre, x + (180 - fm.stringWidth(t.nombre)) / 2, y + 205);
            g2.setFont(new Font("Monospaced", Font.PLAIN, 11));
            fm = g2.getFontMetrics();
            g2.setColor(Color.GRAY);
            g2.drawString(t.descripcion, x + (180 - fm.stringWidth(t.descripcion)) / 2, y + 225);
            barraStat(g2, "VELOCIDAD", t.velocidad, 9, x + 14, y + 260, AZUL);
            barraStat(g2, "DAÑO", t.dano + niveles[i][0], 7, x + 14, y + 306, ROJO);
            barraStat(g2, "VIDAS", t.vidas + niveles[i][1], 10, x + 14, y + 352, TURQ);
            barraStat(g2, "CADENCIA", 30 - t.cadencia, 25, x + 14, y + 398, AMARILLO);
        }
        drawCentered(g2, "MEJORAS INDEPENDIENTES POR NAVE", HEIGHT - 110,
                new Font("Monospaced", Font.BOLD, 15), AMARILLO);
        drawCentered(g2, "← → cambiar    ENTER despegar    ESC menú", HEIGHT - 70,
                new Font("Monospaced", Font.PLAIN, 14), Color.LIGHT_GRAY);
    }
    private void barraStat(Graphics2D g2, String et, double v, double max, int x, int y, Color c) {
        g2.setFont(new Font("Monospaced", Font.PLAIN, 12));
        g2.setColor(Color.LIGHT_GRAY);
        g2.drawString(et, x, y);
        g2.setColor(new Color(40, 50, 80));
        g2.fillRect(x, y + 6, 152, 10);
        g2.setColor(c);
        g2.fillRect(x, y + 6, (int) (152 * Math.min(1.0, v / max)), 10);
        g2.setColor(Color.WHITE);
        g2.drawRect(x, y + 6, 152, 10);
    }
    private void dibujarTienda(Graphics2D g2) {
        drawCentered(g2, "TIENDA DE MEJORAS", 52, new Font("Monospaced", Font.BOLD, 32), ROJO);
        dibujarPanel(g2, 30, 72, WIDTH - 60, 600, TURQ);
        drawCentered(g2, "CRÉDITOS: " + creditos, 104, new Font("Monospaced", Font.BOLD, 20), AMARILLO);
        drawCentered(g2, "NAVE: < " + nave.nombre + " >", 130, new Font("Monospaced", Font.BOLD, 16), TURQ);
        for (int i = 0; i < 4; i++) {
            int y0 = 148 + i * 110;
            boolean sel = (i == tiendaSel);
            dibujarPanel(g2, 50, y0, WIDTH - 100, 96, sel ? Color.WHITE : new Color(70, 80, 110));
            g2.setFont(new Font("Monospaced", Font.BOLD, 19));
            g2.setColor(sel ? TURQ : Color.LIGHT_GRAY);
            g2.drawString(TIENDA_NOMBRES[i], 70, y0 + 28);
            g2.setFont(new Font("Monospaced", Font.PLAIN, 12));
            g2.setColor(Color.LIGHT_GRAY);
            g2.drawString(TIENDA_DESC[i], 70, y0 + 50);
            for (int j = 0; j < NIVEL_MAX[i]; j++) {
                g2.setColor(j < niveles[naveSel][i] ? AMARILLO : new Color(50, 60, 90));
                g2.fillRect(70 + j * 24, y0 + 64, 18, 16);
                g2.setColor(Color.WHITE);
                g2.drawRect(70 + j * 24, y0 + 64, 18, 16);
            }
            g2.setFont(new Font("Monospaced", Font.BOLD, 16));
            if (niveles[naveSel][i] >= NIVEL_MAX[i]) {
                g2.setColor(TURQ);
                g2.drawString("MÁXIMO", 470, y0 + 52);
            } else {
                g2.setColor(creditos >= coste(i) ? AMARILLO : ROJO);
                g2.drawString("COSTE: " + coste(i), 440, y0 + 52);
            }
        }
        boolean selReset = (tiendaSel == 4);
        g2.setColor(selReset ? ROJO : new Color(130, 35, 35));
        g2.fillRoundRect(BTN_RESET.x, BTN_RESET.y, BTN_RESET.width, BTN_RESET.height, 12, 12);
        g2.setColor(selReset ? Color.WHITE : ROJO);
        g2.setStroke(new BasicStroke(2f));
        g2.drawRoundRect(BTN_RESET.x, BTN_RESET.y, BTN_RESET.width, BTN_RESET.height, 12, 12);
        g2.setStroke(new BasicStroke(1f));
        drawCentered(g2, "REINICIAR STATS A 0", BTN_RESET.y + 27, new Font("Monospaced", Font.BOLD, 16), Color.WHITE);
        if (mensajeTicks > 0) {
            drawCentered(g2, mensajeTienda, 708, new Font("Monospaced", Font.BOLD, 17), Color.WHITE);
        }
        drawCentered(g2, "↑ ↓ elegir   ← → nave   ENTER confirmar   ESC volver", HEIGHT - 45,
                new Font("Monospaced", Font.PLAIN, 13), Color.LIGHT_GRAY);
    }
    private void dibujarRanking(Graphics2D g2) {
        drawCentered(g2, "MEJORES PUNTUACIONES", 80, new Font("Monospaced", Font.BOLD, 32), ROJO);
        dibujarPanel(g2, 60, 110, WIDTH - 120, 560, TURQ);
        drawCentered(g2, "POS  JUGADOR       PUNTOS", 155, new Font("Monospaced", Font.BOLD, 18), Color.LIGHT_GRAY);
        Font f = new Font("Monospaced", Font.BOLD, 22);
        for (int i = 0; i < 10; i++) {
            String linea;
            Color c;
            if (i < ranking.size()) {
                Registro r = ranking.get(i);
                linea = String.format("%2d.  %-10s %9d", i + 1, r.nombre, r.puntos);
                if (i == 0) c = new Color(255, 215, 0);
                else if (i == 1) c = new Color(210, 210, 220);
                else if (i == 2) c = new Color(205, 127, 50);
                else c = Color.WHITE;
                if (r.nombre.equalsIgnoreCase(nombreUltimo)) c = TURQ;
            } else {
                linea = String.format("%2d.  %-10s %9s", i + 1, "---", "---");
                c = Color.GRAY;
            }
            drawCentered(g2, linea, 205 + i * 46, f, c);
        }
        drawCentered(g2, "ENTER / ESC volver", HEIGHT - 70, new Font("Monospaced", Font.PLAIN, 14), Color.LIGHT_GRAY);
    }
    // ---------------------------------------------------------------- Pantalla de juego
    private void dibujarJuego(Graphics2D g2) {
        AffineTransform original = g2.getTransform();
        if (shakeTicks > 0) {
            g2.translate(rand.nextInt(7) - 3, rand.nextInt(7) - 3);
        }
        for (Enemy en : enemies) drawEnemy(g2, en);
        if (boss != null) drawBoss(g2, boss);
        for (PowerUp p : powerUps) {
            dibujarPowerUp(g2, p);
        }
        for (Bullet b : playerBullets) {
            if (b.homing) {
                g2.setColor(b.color);
                g2.fillOval((int) b.x - 3, (int) b.y - 6, 6, 12);
                g2.setColor(Color.YELLOW);
                g2.fillOval((int) b.x - 1, (int) b.y + 4, 3, 6);
            } else {
                g2.setColor(new Color(b.color.getRed(), b.color.getGreen(), b.color.getBlue(), 90));
                g2.fillRect((int) b.x - 3, (int) b.y - 9, 6, 16);
                g2.setColor(b.color);
                g2.fillRect((int) b.x - 2, (int) b.y - 8, 4, 14);
            }
        }
        for (Bullet b : enemyBullets) {
            if (b.label != null) {
                int bx = (int) b.x;
                int by = (int) b.y;
                g2.setFont(new Font("Monospaced", Font.BOLD, 9));
                int w = Math.max(22, g2.getFontMetrics().stringWidth(b.label) + 8);
                g2.setColor(b.color);
                g2.fillRoundRect(bx - w / 2, by - 7, w, 14, 7, 7);
                g2.setColor(Color.WHITE);
                g2.drawRoundRect(bx - w / 2, by - 7, w, 14, 7, 7);
                g2.drawString(b.label, bx - g2.getFontMetrics().stringWidth(b.label) / 2, by + 3);
            } else {
                g2.setColor(b.color);
                g2.fillOval((int) b.x - 4, (int) b.y - 4, 8, 8);
                g2.setColor(Color.WHITE);
                g2.fillOval((int) b.x - 1, (int) b.y - 1, 3, 3);
            }
        }
        // Jugador
        if (estado != Estado.GAME_OVER && (invulnerableTicks == 0 || (invulnerableTicks / 4) % 2 == 0)) {
            drawShip(g2, playerX, playerY, 1.0, nave, nave.color);
            for (int i = 0; i < numMinis; i++) {
                drawShip(g2, miniX(i), playerY + 6, 0.6, TipoNave.HALCON, AMARILLO);
            }
            if (hasShield) {
                g2.setColor(new Color(45, 212, 191, 50));
                g2.fillOval(playerX - 28, playerY - 28, 56, 56);
                g2.setColor(new Color(45, 212, 191, 200));
                g2.setStroke(new BasicStroke(2f));
                g2.drawOval(playerX - 28, playerY - 28, 56, 56);
                g2.setStroke(new BasicStroke(1f));
            }
        }
        for (Particle pt : particles) {
            if (pt.label != null) {
                g2.setFont(new Font("Monospaced", Font.BOLD, 14));
                g2.setColor(pt.color);
                g2.drawString(pt.label, (int) pt.x, (int) pt.y);
            } else {
                g2.setColor(pt.color);
                g2.fillRect((int) pt.x, (int) pt.y, 3, 3);
            }
        }
        g2.setTransform(original);
        if (novaFlashTicks > 0) {
            g2.setColor(new Color(255, 255, 255, Math.min(180, novaFlashTicks * 15)));
            g2.fillRect(0, 0, WIDTH, HEIGHT);
        }
        if (waveBannerTicks > 0 && estado == Estado.JUGANDO) {
            int alpha = Math.min(220, waveBannerTicks * 6);
            g2.setColor(new Color(8, 12, 30, Math.min(185, alpha)));
            g2.fillRoundRect(WIDTH / 2 - 175, HEIGHT / 2 - 55, 350, 78, 16, 16);
            g2.setColor(boss != null ? ROJO : TURQ);
            g2.setStroke(new BasicStroke(2f));
            g2.drawRoundRect(WIDTH / 2 - 175, HEIGHT / 2 - 55, 350, 78, 16, 16);
            g2.setStroke(new BasicStroke(1f));
            String titulo = (boss != null)
                    ? (boss.tipo == 3 ? "¡JEFE FINAL: GROK!" : "¡JEFE: " + BOSS_NOMBRES[boss.tipo] + "!")
                    : "OLEADA " + wave;
            drawCentered(g2, titulo, HEIGHT / 2 - 14, new Font("Monospaced", Font.BOLD, 26),
                    boss != null ? AMARILLO : Color.WHITE);
            if (!bannerTextoExtra.isEmpty()) {
                drawCentered(g2, bannerTextoExtra, HEIGHT / 2 + 12, new Font("Monospaced", Font.BOLD, 13), TURQ);
            }
        }
        dibujarHUD(g2);
        if (estado == Estado.PAUSA) {
            dibujarOverlay(g2, "PAUSA", "Pulsa P para continuar", "M: abandonar y volver al menú");
        } else if (estado == Estado.GAME_OVER) {
            dibujarOverlay(g2, "GAME OVER", "Puntos: " + score + "   Créditos: +" + creditosPartida,
                    "R reintentar  T tienda  K ranking  M menú");
        }
    }
    private void dibujarPowerUp(Graphics2D g2, PowerUp p) {
        int px = (int) p.x;
        int py = (int) p.y;
        Color pc = p.getColor();
        double pulso = 1.0 + 0.12 * Math.sin(tick * 0.18);
        int rAura = (int) (20 * pulso);
        g2.setColor(new Color(pc.getRed(), pc.getGreen(), pc.getBlue(), 45));
        g2.fillOval(px - rAura, py - rAura, rAura * 2, rAura * 2);
        int[] hx = new int[6];
        int[] hy = new int[6];
        for (int i = 0; i < 6; i++) {
            double a = Math.PI / 6 + i * Math.PI / 3;
            hx[i] = px + (int) Math.round(Math.cos(a) * 15);
            hy[i] = py + (int) Math.round(Math.sin(a) * 15);
        }
        g2.setPaint(new GradientPaint(px, py - 14, pc.brighter(), px, py + 14, pc.darker().darker()));
        g2.fillPolygon(hx, hy, 6);
        g2.setPaint(null);
        g2.setColor(Color.WHITE);
        g2.setStroke(new BasicStroke(1.8f));
        g2.drawPolygon(hx, hy, 6);
        g2.setStroke(new BasicStroke(1f));
        g2.setColor(new Color(255, 255, 255, 215));
        switch (p.kind) {
            case "D":
                g2.setStroke(new BasicStroke(2f));
                g2.drawLine(px - 6, py - 2, px, py - 8);
                g2.drawLine(px + 6, py - 2, px, py - 8);
                g2.drawLine(px - 6, py + 4, px, py - 2);
                g2.drawLine(px + 6, py + 4, px, py - 2);
                g2.setStroke(new BasicStroke(1f));
                break;
            case "R":
                poly(g2, Color.WHITE, px, py, 1.0, 2, -9, -5, 1, 0, 1, -2, 9, 5, -1, 0, -1);
                break;
            case "S":
                poly(g2, Color.WHITE, px, py, 1.0, 0, -8, 7, -4, 6, 4, 0, 9, -6, 4, -7, -4);
                poly(g2, pc.darker(), px, py, 1.0, 0, -5, 4, -2, 3, 3, 0, 6, -3, 3, -4, -2);
                break;
            case "W":
                poly(g2, Color.WHITE, px, py, 1.0, 0, -8, -8, 6, -3, 3, 0, 6, 3, 3, 8, 6);
                break;
            default:
                for (int i = 0; i < 4; i++) {
                    double a = tick * 0.08 + i * Math.PI / 4;
                    g2.drawLine(px - (int) (Math.cos(a) * 8), py - (int) (Math.sin(a) * 8),
                            px + (int) (Math.cos(a) * 8), py + (int) (Math.sin(a) * 8));
                }
                g2.fillOval(px - 3, py - 3, 6, 6);
                break;
        }
        g2.setFont(new Font("Monospaced", Font.BOLD, 10));
        g2.setColor(Color.WHITE);
        g2.drawString(p.kind, px + 9, py + 14);
    }
    private void dibujarHUD(Graphics2D g2) {
        dibujarPanel(g2, 8, 6, WIDTH - 16, 34, new Color(70, 80, 120));
        g2.setFont(new Font("Monospaced", Font.BOLD, 15));
        g2.setColor(ROJO);
        g2.drawString("PUNTOS: " + score, 20, 28);
        g2.setColor(TURQ);
        g2.drawString("RÉCORD: " + highScore, 175, 28);
        g2.setColor(Color.WHITE);
        g2.drawString("OL:" + wave + (ciclo > 1 ? " C" + ciclo : ""), 345, 28);
        g2.setColor(AMARILLO);
        g2.drawString("CRÉD: " + creditos, 465, 28);
        dibujarPanel(g2, 8, HEIGHT - 62, WIDTH - 16, 56, new Color(70, 80, 120));
        for (int i = 0; i < lives; i++) {
            drawShip(g2, 30 + i * 26, HEIGHT - 40, 0.5, nave, nave.color);
        }
        g2.setFont(new Font("Monospaced", Font.BOLD, 13));
        g2.setColor(AMARILLO);
        g2.drawString("ARMA: " + ARMAS[weaponLevel - 1], 330, HEIGHT - 36);
        g2.setFont(new Font("Monospaced", Font.PLAIN, 11));
        g2.setColor(Color.LIGHT_GRAY);
        String estadoTxt = String.format("ESCUDO:%s MINIS:%d DAÑO:%d RÁPIDO:%s AUTO[F]:%s",
                hasShield ? "SÍ" : "NO", numMinis, dano(),
                rapidFireTicks > 0 ? (rapidFireTicks / 60 + "s") : "NO", autoFire ? "ON" : "OFF");
        g2.drawString(estadoTxt, 20, HEIGHT - 14);
    }
    private void dibujarOverlay(Graphics2D g2, String titulo, String sub, String hint) {
        dibujarPanel(g2, 50, HEIGHT / 2 - 110, WIDTH - 100, 220, TURQ);
        drawCentered(g2, titulo, HEIGHT / 2 - 40, new Font("Monospaced", Font.BOLD, 38), ROJO);
        drawCentered(g2, sub, HEIGHT / 2 + 10, new Font("Monospaced", Font.BOLD, 18), Color.WHITE);
        if (!hint.isEmpty()) {
            drawCentered(g2, hint, HEIGHT / 2 + 60, new Font("Monospaced", Font.PLAIN, 14), Color.LIGHT_GRAY);
        }
    }
    // ---------------------------------------------------------------- Sprites
    private void poly(Graphics2D g2, Color c, int cx, int cy, double s, int... p) {
        int n = p.length / 2;
        int[] xs = new int[n];
        int[] ys = new int[n];
        for (int i = 0; i < n; i++) {
            xs[i] = (int) (cx + p[2 * i] * s);
            ys[i] = (int) (cy + p[2 * i + 1] * s);
        }
        g2.setColor(c);
        g2.fillPolygon(xs, ys, n);
    }
    private void drawShip(Graphics2D g2, int cx, int cy, double s, TipoNave t, Color col) {
        int f = 8 + (tick / 2) % 3 * 3;
        Color llamaExt = new Color(255, 130, 30);
        Color llamaInt = new Color(255, 240, 160);
        Color oscuro = col.darker().darker();
        Color medio = col.darker();
        switch (t) {
            case BASTION:
                poly(g2, llamaExt, cx, cy, s, -13, 17, -5, 17, -9, 17 + f);
                poly(g2, llamaInt, cx, cy, s, -11, 17, -7, 17, -9, 13 + f);
                poly(g2, llamaExt, cx, cy, s, 5, 17, 13, 17, 9, 17 + f);
                poly(g2, llamaInt, cx, cy, s, 7, 17, 11, 17, 9, 13 + f);
                poly(g2, oscuro, cx, cy, s, -24, -4, -14, -12, -14, 16, -24, 14);
                poly(g2, oscuro, cx, cy, s, 24, -4, 14, -12, 14, 16, 24, 14);
                g2.setColor(new Color(180, 220, 255));
                g2.fillRect((int) (cx - 22 * s), (int) (cy - 14 * s), (int) (3 * s), (int) (10 * s));
                g2.fillRect((int) (cx + 19 * s), (int) (cy - 14 * s), (int) (3 * s), (int) (10 * s));
                g2.setPaint(new GradientPaint(cx, (int) (cy - 22 * s), col.brighter(),
                        cx, (int) (cy + 18 * s), medio));
                g2.fillRoundRect((int) (cx - 14 * s), (int) (cy - 14 * s), (int) (28 * s), (int) (32 * s),
                        (int) (10 * s), (int) (10 * s));
                g2.setPaint(null);
                poly(g2, col.brighter(), cx, cy, s, 0, -26, -10, -12, 10, -12);
                poly(g2, medio, cx, cy, s, -6, 4, 6, 4, 8, 16, -8, 16);
                g2.setColor(ROJO);
                g2.fillRoundRect((int) (cx - 5 * s), (int) (cy - 10 * s), (int) (10 * s), (int) (13 * s),
                        (int) (4 * s), (int) (4 * s));
                g2.setColor(new Color(255, 220, 200, 180));
                g2.fillRect((int) (cx - 2 * s), (int) (cy - 8 * s), (int) (2 * s), (int) (7 * s));
                break;
            case RELAMPAGO:
                poly(g2, llamaExt, cx, cy, s, -10, 12, -4, 12, -7, 12 + f);
                poly(g2, llamaInt, cx, cy, s, -8, 12, -6, 12, -7, 8 + f);
                poly(g2, llamaExt, cx, cy, s, 4, 12, 10, 12, 7, 12 + f);
                poly(g2, llamaInt, cx, cy, s, 6, 12, 8, 12, 7, 8 + f);
                g2.setPaint(new GradientPaint(cx, (int) (cy - 26 * s), col.brighter(),
                        cx, (int) (cy + 18 * s), medio));
                poly(g2, col, cx, cy, s, 0, -27, -21, 19, -8, 11, 0, 16, 8, 11, 21, 19);
                g2.setPaint(null);
                poly(g2, oscuro, cx, cy, s, 0, -26, -5, 2, 0, 13, 5, 2);
                poly(g2, new Color(120, 255, 140), cx, cy, s, -21, 19, -18, 9, -15, 15);
                poly(g2, new Color(120, 255, 140), cx, cy, s, 21, 19, 18, 9, 15, 15);
                poly(g2, ROJO, cx, cy, s, 0, -16, -4, 0, 0, 3, 4, 0);
                poly(g2, Color.WHITE, cx, cy, s, -1, -12, -2, -3, 0, -5);
                break;
            default:
                poly(g2, llamaExt, cx, cy, s, -5, 15, 5, 15, 0, 16 + f);
                poly(g2, llamaInt, cx, cy, s, -2, 15, 2, 15, 0, 11 + f);
                poly(g2, medio, cx, cy, s, -4, -3, -23, 16, -18, 20, -5, 12);
                poly(g2, medio, cx, cy, s, 4, -3, 23, 16, 18, 20, 5, 12);
                poly(g2, ROJO, cx, cy, s, -8, 4, -18, 14, -16, 17, -7, 9);
                poly(g2, ROJO, cx, cy, s, 8, 4, 18, 14, 16, 17, 7, 9);
                g2.setColor(Color.WHITE);
                g2.fillRect((int) (cx - 22 * s), (int) (cy + 8 * s), (int) (2 * s), (int) (9 * s));
                g2.fillRect((int) (cx + 20 * s), (int) (cy + 8 * s), (int) (2 * s), (int) (9 * s));
                poly(g2, col.brighter(), cx, cy, s, 0, -23, -8, 3, -5, 16, 5, 16, 8, 3);
                poly(g2, oscuro, cx, cy, s, -3, 7, 3, 7, 4, 16, -4, 16);
                g2.setColor(new Color(45, 212, 191));
                g2.fillOval((int) (cx - 3.5 * s), (int) (cy - 11 * s), (int) (7 * s), (int) (13 * s));
                g2.setColor(Color.WHITE);
                g2.fillOval((int) (cx - 2 * s), (int) (cy - 9 * s), (int) (2 * s), (int) (5 * s));
                break;
        }
    }
    private void drawEnemy(Graphics2D g2, Enemy en) {
        int x = (int) en.x;
        int y = (int) en.y;
        boolean arriba = ((tick + en.fase) / 14) % 2 == 0;
        Color c = en.getColor();
        if (en.claudeBot) {
            int paso = arriba ? 0 : 2;
            g2.setColor(NARANJA_CLAUDE);
            g2.fillRect(x - 16, y - 2, 4, 7);
            g2.fillRect(x + 12, y - 2, 4, 7);
            g2.fillRect(x - 9, y + 9, 3, 5 + paso);
            g2.fillRect(x - 4, y + 9, 3, 5 + (2 - paso));
            g2.fillRect(x + 1, y + 9, 3, 5 + paso);
            g2.fillRect(x + 6, y + 9, 3, 5 + (2 - paso));
            g2.fillRect(x - 12, y - 10, 24, 19);
            g2.setColor(Color.WHITE);
            g2.fillRect(x - 7, y - 5, 3, 5);
            g2.fillRect(x + 4, y - 5, 3, 5);
            return;
        }
        if (en.type == 2) {
            int wy = arriba ? -14 : 4;
            poly(g2, c.darker(), x, y, 1.0, -10, -4, -26, wy, -12, 6);
            poly(g2, c.darker(), x, y, 1.0, 10, -4, 26, wy, 12, 6);
            g2.setColor(c);
            g2.fillRoundRect(x - 12, y - 11, 24, 22, 10, 10);
            g2.setColor(AMARILLO);
            g2.fillRect(x - 7, y - 15, 3, 5);
            g2.fillRect(x + 4, y - 15, 3, 5);
            g2.setColor(Color.BLACK);
            g2.fillRect(x - 7, y - 4, 5, 5);
            g2.fillRect(x + 2, y - 4, 5, 5);
            g2.setColor(Color.WHITE);
            g2.fillRect(x - 6, y - 3, 2, 2);
            g2.fillRect(x + 3, y - 3, 2, 2);
        } else if (en.type == 1) {
            int h = arriba ? 22 : 12;
            g2.setColor(c.darker());
            g2.fillOval(x - 26, y - h / 2, 20, h);
            g2.fillOval(x + 6, y - h / 2, 20, h);
            g2.setColor(c);
            g2.fillOval(x - 7, y - 10, 14, 20);
            g2.setColor(AMARILLO);
            g2.fillRect(x - 4, y - 5, 3, 3);
            g2.fillRect(x + 1, y - 5, 3, 3);
            g2.setColor(Color.WHITE);
            g2.drawLine(x - 3, y - 10, x - 8, y - 17);
            g2.drawLine(x + 3, y - 10, x + 8, y - 17);
        } else {
            int h = arriba ? 16 : 8;
            g2.setColor(new Color(255, 255, 255, 140));
            g2.fillOval(x - 20, y - 10 - h / 2, 14, h);
            g2.fillOval(x + 6, y - 10 - h / 2, 14, h);
            g2.setColor(c);
            g2.fillOval(x - 10, y - 8, 20, 16);
            g2.setColor(Color.BLACK);
            g2.fillRect(x - 2, y - 8, 4, 16);
            poly(g2, c.darker(), x, y, 1.0, -3, 8, 3, 8, 0, 15);
            g2.setColor(ROJO);
            g2.fillRect(x - 7, y - 4, 3, 3);
            g2.fillRect(x + 4, y - 4, 3, 3);
        }
    }
    private void drawBoss(Graphics2D g2, Boss b) {
        int x = (int) b.x;
        int y = (int) b.y;
        boolean furia = b.hp <= b.maxHp / 2;
        int barW = 240;
        int barX = (WIDTH - barW) / 2;
        g2.setFont(new Font("Monospaced", Font.BOLD, 12));
        g2.setColor(Color.WHITE);
        String nom = BOSS_NOMBRES[b.tipo] + (ciclo > 1 ? " (C" + ciclo + ")" : "");
        g2.drawString(nom, barX + (barW - g2.getFontMetrics().stringWidth(nom)) / 2, 52);
        g2.setColor(Color.DARK_GRAY);
        g2.fillRect(barX, 56, barW, 10);
        g2.setColor(ROJO);
        g2.fillRect(barX, 56, (int) ((double) Math.max(0, b.hp) / b.maxHp * barW), 10);
        g2.setColor(Color.WHITE);
        g2.drawRect(barX, 56, barW, 10);
        switch (b.tipo) {
            case 0: { // CLAUDE: robot naranja gigante exacto
                dibujarRayoCentral(g2, y, b.fase == 1, b.fase == 2);
                Color coral = furia ? new Color(240, 105, 65) : NARANJA_CLAUDE;
                int bob = (int) (Math.sin(tick * 0.08) * 3);
                int cy = y + bob;
                g2.setColor(coral);
                g2.fillRect(x - 76, cy - 2, 22, 22);
                g2.fillRect(x + 54, cy - 2, 22, 22);
                g2.fillRect(x - 42, cy + 28, 12, 20);
                g2.fillRect(x - 22, cy + 28, 12, 20);
                g2.fillRect(x + 10, cy + 28, 12, 20);
                g2.fillRect(x + 30, cy + 28, 12, 20);
                g2.fillRect(x - 54, cy - 34, 108, 62);
                g2.setColor(Color.WHITE);
                g2.fillRect(x - 32, cy - 18, 12, 22);
                g2.fillRect(x + 20, cy - 18, 12, 22);
                break;
            }
            case 1: { // GEMINI: óvalo metálico + estrella 4 colores + brazos macizos acorazados
                if (b.fase == 1 || b.fase == 2) {
                    dibujarZonaAlerta(g2, y, b.zonaX, b.zonaW, b.fase == 2);
                }
                dibujarBrazoGeminiMasivo(g2, b, -1);
                dibujarBrazoGeminiMasivo(g2, b, 1);
                g2.setPaint(new GradientPaint(x, y - 38, new Color(75, 95, 145), x, y + 38, new Color(26, 34, 62)));
                g2.fillOval(x - 72, y - 38, 144, 76);
                g2.setPaint(null);
                g2.setColor(new Color(140, 200, 255));
                g2.setStroke(new BasicStroke(3f));
                g2.drawOval(x - 72, y - 38, 144, 76);
                g2.setStroke(new BasicStroke(1f));
                Path2D star = new Path2D.Double();
                double R = 28 + Math.sin(tick * 0.08) * 1.5;
                double c = 7.5;
                star.moveTo(x, y - R);
                star.quadTo(x + c, y - c, x + R, y);
                star.quadTo(x + c, y + c, x, y + R);
                star.quadTo(x - c, y + c, x - R, y);
                star.quadTo(x - c, y - c, x, y - R);
                star.closePath();
                Shape clipPrevio = g2.getClip();
                g2.clip(star);
                float[] fr = {0f, 1f};
                g2.setColor(new Color(49, 134, 255));
                g2.fillRect(x - 34, y - 34, 68, 68);
                g2.setPaint(new RadialGradientPaint(x, y - 22, 32, fr,
                        new Color[]{new Color(255, 65, 65), new Color(255, 65, 65, 0)}));
                g2.fillRect(x - 34, y - 34, 68, 68);
                g2.setPaint(new RadialGradientPaint(x - 22, y, 32, fr,
                        new Color[]{new Color(251, 188, 5), new Color(251, 188, 5, 0)}));
                g2.fillRect(x - 34, y - 34, 68, 68);
                g2.setPaint(new RadialGradientPaint(x, y + 22, 32, fr,
                        new Color[]{new Color(52, 168, 83), new Color(52, 168, 83, 0)}));
                g2.fillRect(x - 34, y - 34, 68, 68);
                g2.setPaint(null);
                g2.setClip(clipPrevio);
                g2.setColor(Color.WHITE);
                g2.setStroke(new BasicStroke(2f));
                g2.draw(star);
                g2.setStroke(new BasicStroke(1f));
                break;
            }
            case 2: { // CHATGPT: nudo hexagonal + escopetas/ametralladoras + ruleta vistosa al recargar
                Color verde = (b.shotgunTicks > 0) ? AMARILLO : (furia ? new Color(35, 225, 175) : new Color(16, 163, 127));
                dibujarArmaLateral(g2, x - 52, y + 6, verde, b.reloadTicks > 0);
                dibujarArmaLateral(g2, x + 52, y + 6, verde, b.reloadTicks > 0);
                if (b.reloadTicks == 0) {
                    g2.setColor(b.shotgunTicks > 0 ? new Color(250, 204, 21, 70) : new Color(35, 225, 175, 55));
                    g2.fillOval(x - 48, y - 48, 96, 96);
                }
                AffineTransform oldAt = g2.getTransform();
                g2.rotate(b.ang, x, y);
                g2.setColor(Color.WHITE);
                g2.setStroke(new BasicStroke(6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                for (int i = 0; i < 6; i++) {
                    double a = i * Math.PI / 3;
                    int px = x + (int) (Math.cos(a) * 16);
                    int py = y + (int) (Math.sin(a) * 16);
                    g2.drawOval(px - 17, py - 17, 34, 34);
                }
                g2.setColor(verde);
                g2.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                for (int i = 0; i < 6; i++) {
                    double a = i * Math.PI / 3;
                    int px = x + (int) (Math.cos(a) * 16);
                    int py = y + (int) (Math.sin(a) * 16);
                    g2.drawOval(px - 17, py - 17, 34, 34);
                }
                int[] hx = new int[6];
                int[] hy = new int[6];
                for (int i = 0; i < 6; i++) {
                    double a = i * Math.PI / 3;
                    hx[i] = x + (int) (Math.cos(a) * 13);
                    hy[i] = y + (int) (Math.sin(a) * 13);
                }
                g2.setColor(Color.BLACK);
                g2.fillPolygon(hx, hy, 6);
                g2.setColor(Color.WHITE);
                g2.setStroke(new BasicStroke(2.5f));
                g2.drawPolygon(hx, hy, 6);
                g2.setTransform(oldAt);
                g2.setStroke(new BasicStroke(1f));
                if (b.reloadTicks > 0) {
                    dibujarRuletaVistosa(g2, b, x, y + 86);
                } else if (b.buffBannerTicks > 0) {
                    g2.setFont(new Font("Monospaced", Font.BOLD, 13));
                    int rw = g2.getFontMetrics().stringWidth(b.buffText) + 20;
                    g2.setColor(new Color(16, 163, 127, 230));
                    g2.fillRoundRect(x - rw / 2, y - 68, rw, 24, 10, 10);
                    g2.setColor(AMARILLO);
                    g2.setStroke(new BasicStroke(2f));
                    g2.drawRoundRect(x - rw / 2, y - 68, rw, 24, 10, 10);
                    g2.setStroke(new BasicStroke(1f));
                    g2.setColor(Color.WHITE);
                    g2.drawString(b.buffText, x - rw / 2 + 10, y - 51);
                } else if (b.shotgunTicks > 0) {
                    g2.setFont(new Font("Monospaced", Font.BOLD, 12));
                    g2.setColor(AMARILLO);
                    g2.drawString("ESCOPETAS " + (b.shotgunTicks / 60 + 1) + "s", x - 48, y - 46);
                }
                break;
            }
            default: { // GROK fusionado (incluye brazos macizos de Gemini)
                if (b.fase == 1 || b.fase == 2) {
                    dibujarRayoCentral(g2, y, b.fase == 1, b.fase == 2);
                }
                if (b.fase == 3 || b.fase == 4) {
                    dibujarZonaAlerta(g2, y, b.zonaX, b.zonaW, b.fase == 4);
                }
                dibujarBrazoGeminiMasivo(g2, b, -1);
                dibujarBrazoGeminiMasivo(g2, b, 1);
                boolean blindado = b.turretL > 0 || b.turretR > 0;
                Color anillo = blindado ? new Color(180, 195, 220) : (furia ? ROJO : Color.WHITE);
                g2.setColor(new Color(10, 12, 22));
                g2.fillOval(x - 36, y - 36, 72, 72);
                g2.setColor(anillo);
                g2.setStroke(new BasicStroke(6f));
                g2.drawOval(x - 32, y - 32, 64, 64);
                g2.setColor(furia ? AMARILLO : TURQ);
                g2.setStroke(new BasicStroke(6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.drawLine(x - 30, y + 30, x + 32, y - 32);
                g2.setStroke(new BasicStroke(1f));
                if (blindado) {
                    g2.setColor(new Color(45, 212, 191, 140));
                    g2.drawOval(x - 42, y - 42, 84, 84);
                }
                if (b.reloadTicks > 0) {
                    g2.setFont(new Font("Monospaced", Font.BOLD, 11));
                    g2.setColor(new Color(74, 222, 128));
                    g2.drawString("RECARGANDO $", x - 42, y - 46);
                }
                dibujarTorreta(g2, x - 62, y + 14, b.turretL, b.turretMax);
                dibujarTorreta(g2, x + 62, y + 14, b.turretR, b.turretMax);
                break;
            }
        }
    }
    private void dibujarRuletaVistosa(Graphics2D g2, Boss b, int cx, int cy) {
        int panelW = 286;
        int panelH = 82;
        int px = cx - panelW / 2;
        int py = cy - panelH / 2;
        g2.setColor(new Color(8, 12, 34, 235));
        g2.fillRoundRect(px, py, panelW, panelH, 14, 14);
        g2.setColor((tick / 4) % 2 == 0 ? AMARILLO : TURQ);
        g2.setStroke(new BasicStroke(2.5f));
        g2.drawRoundRect(px, py, panelW, panelH, 14, 14);

        int wx = px + 42;
        int wy = cy;
        int wr = 29;
        Color[] segColors = {new Color(34, 197, 94), new Color(56, 189, 248), new Color(245, 158, 11)};
        int spinAngle;
        int activeIdx;
        if (b.rouletteSpinTicks > 24) {
            spinAngle = (tick * 22) % 360;
            activeIdx = (tick / 5) % 3;
        } else {
            spinAngle = (b.rouletteChoice * 120 + 90) % 360;
            activeIdx = b.rouletteChoice;
        }
        for (int i = 0; i < 3; i++) {
            g2.setColor(segColors[i]);
            g2.fillArc(wx - wr, wy - wr, wr * 2, wr * 2, spinAngle + i * 120, 120);
        }
        g2.setColor(Color.WHITE);
        g2.setStroke(new BasicStroke(2.5f));
        g2.drawOval(wx - wr, wy - wr, wr * 2, wr * 2);
        g2.fillOval(wx - 7, wy - 7, 14, 14);
        poly(g2, ROJO, wx, wy - wr - 2, 1.0, 0, 8, -7, -4, 7, -4);

        g2.setFont(new Font("Monospaced", Font.BOLD, 11));
        g2.setColor(AMARILLO);
        g2.drawString("RECARGANDO — RULETA DE BUFF", px + 84, py + 18);
        String[] cortas = {"MUNICIÓN+", "VIDA+20%", "ESCOPETA"};
        for (int i = 0; i < 3; i++) {
            int cxCard = px + 84 + i * 64;
            int cyCard = py + 26;
            boolean sel = (i == activeIdx);
            g2.setColor(sel ? segColors[i] : new Color(24, 34, 64));
            g2.fillRoundRect(cxCard, cyCard, 58, 42, 8, 8);
            g2.setColor(sel ? Color.WHITE : segColors[i]);
            g2.setStroke(new BasicStroke(sel ? 2.5f : 1.5f));
            g2.drawRoundRect(cxCard, cyCard, 58, 42, 8, 8);
            g2.setFont(new Font("Monospaced", Font.BOLD, 10));
            g2.setColor(sel ? Color.BLACK : Color.WHITE);
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(cortas[i], cxCard + (58 - fm.stringWidth(cortas[i])) / 2, cyCard + 25);
        }
        g2.setStroke(new BasicStroke(1f));
    }
    private void dibujarBrazoGeminiMasivo(Graphics2D g2, Boss b, int lado) {
        int bx = (int) b.x;
        int by = (int) b.y;
        boolean esCargando = (b.tipo == 1) ? (b.fase == 1) : (b.fase == 3);
        boolean esAtacando = (b.tipo == 1) ? (b.fase == 2) : (b.fase == 4);
        boolean cargandoEsteLado = esCargando && (b.armSide == 0 || b.armSide == lado);
        boolean atacandoEsteLado = esAtacando && (b.armSide == 0 || b.armSide == lado);
        boolean activo = cargandoEsteLado || atacandoEsteLado;
        double espera = (b.tipo == 1) ? Math.max(34, 52 - bossKills[1] * 3) : 48.0;
        double cargaProg = cargandoEsteLado ? Math.min(1.0, b.timer / espera) : 0.0;
        int vibX = cargandoEsteLado ? (int) Math.round(Math.sin(tick * 1.6 + lado) * (2 + cargaProg * 4)) : 0;
        int vibY = cargandoEsteLado ? (int) Math.round(Math.cos(tick * 1.9 + lado) * (2 + cargaProg * 3)) : 0;
        Color borde = activo ? (cargandoEsteLado ? AMARILLO : ROJO) : new Color(96, 165, 250);
        Color nucleo = activo ? (cargandoEsteLado ? AMARILLO : ROJO) : new Color(56, 189, 248);

        if (!activo) {
            int ex = Math.max(42, Math.min(WIDTH - 42, bx + lado * 165));
            int ey = by + 76;
            int fx = ex;
            int fy = ey + 86;
            int[] hx = {bx + lado * 56, bx + lado * 145, bx + lado * 178, bx + lado * 155, bx + lado * 68};
            int[] hy = {by - 28, by - 36, by - 4, by + 34, by + 22};
            g2.setPaint(new GradientPaint(hx[0], hy[0], new Color(148, 163, 184), hx[2], hy[3], new Color(30, 41, 59)));
            g2.fillPolygon(hx, hy, 5);
            g2.setPaint(null);
            g2.setColor(borde);
            g2.setStroke(new BasicStroke(2.5f));
            g2.drawPolygon(hx, hy, 5);
            int[] bix = {bx + lado * 125, ex + lado * 28, ex + lado * 22, ex - lado * 22, bx + lado * 92};
            int[] biy = {by + 4, ey - 10, ey + 6, ey + 6, by + 18};
            g2.setPaint(new GradientPaint(bix[0], biy[0], new Color(203, 213, 225), bix[2], biy[2], new Color(71, 85, 105)));
            g2.fillPolygon(bix, biy, 5);
            g2.setPaint(null);
            g2.setColor(new Color(147, 197, 253));
            g2.drawPolygon(bix, biy, 5);
            int[] ax = {ex - 26, ex + 26, fx + 32, fx - 32};
            int[] ay = {ey, ey, fy - 14, fy - 14};
            g2.setPaint(new GradientPaint(ex - 26, ey, new Color(148, 163, 184), fx + 32, fy, new Color(30, 41, 59)));
            g2.fillPolygon(ax, ay, 4);
            g2.setPaint(null);
            g2.setColor(borde);
            g2.drawPolygon(ax, ay, 4);
            g2.setColor(nucleo);
            g2.setStroke(new BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.drawLine(ex, ey + 14, fx, fy - 24);
            g2.setColor(new Color(30, 41, 59));
            g2.fillOval(ex - 22, ey - 22, 44, 44);
            g2.setColor(borde);
            g2.setStroke(new BasicStroke(3f));
            g2.drawOval(ex - 22, ey - 22, 44, 44);
            g2.setColor(new Color(147, 197, 253));
            g2.fillOval(ex - 9, ey - 9, 18, 18);
            int rFist = 30;
            g2.setPaint(new RadialGradientPaint(fx - 9, fy - 9, rFist * 1.4f, new float[]{0f, 0.5f, 1f},
                    new Color[]{new Color(224, 242, 254), new Color(59, 130, 246), new Color(30, 58, 138)}));
            g2.fillOval(fx - rFist, fy - rFist, rFist * 2, rFist * 2);
            g2.setPaint(null);
            g2.setColor(Color.WHITE);
            g2.setStroke(new BasicStroke(2.5f));
            g2.drawOval(fx - rFist, fy - rFist, rFist * 2, rFist * 2);
            g2.setStroke(new BasicStroke(1f));
            return;
        }

        boolean doble = (b.armSide == 0);
        int targetX = doble ? (b.zonaX + lado * 48) : b.zonaX;
        int fistY = cargandoEsteLado
                ? (by + 115 - (int) (cargaProg * 48) + vibY)
                : (int) b.armY;
        int fistX = targetX + vibX;
        int rFist = doble ? 36 : 46;
        int halfForearmTop = doble ? 32 : 48;
        int halfForearmBot = doble ? 35 : 54;
        int elbowY = cargandoEsteLado
                ? (fistY - 56)
                : Math.max(by + 145, Math.min(by + 205, fistY - 125));
        int elbowX = targetX + vibX;
        int shoulderX = bx + lado * (doble ? 54 : 68);
        int shoulderY = by - 6;

        if (!doble) {
            int[] hx = {bx + lado * 56, targetX + lado * 30, targetX - lado * 48, bx + lado * 66};
            int[] hy = {by - 32, by - 26, by + 56, by + 28};
            g2.setPaint(new GradientPaint(hx[0], hy[0], new Color(148, 163, 184), hx[2], hy[2], new Color(30, 41, 59)));
            g2.fillPolygon(hx, hy, 4);
            g2.setPaint(null);
            g2.setColor(borde);
            g2.setStroke(new BasicStroke(3f));
            g2.drawPolygon(hx, hy, 4);
        }

        int[] bix = {
            shoulderX - lado * 16,
            shoulderX + lado * (doble ? 20 : 48),
            elbowX + lado * halfForearmTop,
            elbowX - lado * halfForearmTop
        };
        int[] biy = {shoulderY + 26, shoulderY - 18, elbowY, elbowY};
        g2.setPaint(new GradientPaint(shoulderX, shoulderY, new Color(203, 213, 225), elbowX, elbowY, new Color(71, 85, 105)));
        g2.fillPolygon(bix, biy, 4);
        g2.setPaint(null);
        g2.setColor(borde);
        g2.setStroke(new BasicStroke(2.8f));
        g2.drawPolygon(bix, biy, 4);
        g2.setColor(nucleo);
        g2.setStroke(new BasicStroke(doble ? 5f : 7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.drawLine((shoulderX + elbowX) / 2, shoulderY + 28, elbowX, elbowY - 16);

        int forearmBotY = Math.max(elbowY + 28, fistY - rFist + 14);
        int[] fax = {elbowX - halfForearmTop, elbowX + halfForearmTop, fistX + halfForearmBot, fistX - halfForearmBot};
        int[] fay = {elbowY, elbowY, forearmBotY, forearmBotY};
        g2.setPaint(new GradientPaint(elbowX - halfForearmTop, elbowY, new Color(148, 163, 184),
                fistX + halfForearmBot, forearmBotY, new Color(30, 41, 59)));
        g2.fillPolygon(fax, fay, 4);
        g2.setPaint(null);
        g2.setColor(borde);
        g2.setStroke(new BasicStroke(3f));
        g2.drawPolygon(fax, fay, 4);

        int numPlacas = doble ? 2 : 3;
        int spanY = forearmBotY - elbowY - 26;
        if (spanY > 24) {
            int pw = doble ? 44 : 68;
            int ph = Math.max(10, Math.min(20, spanY / (numPlacas * 2)));
            for (int p = 0; p < numPlacas; p++) {
                int py = elbowY + 22 + (p * spanY) / numPlacas;
                g2.setColor(new Color(15, 23, 42));
                g2.fillRoundRect(fistX - pw / 2, py, pw, ph, 6, 6);
                g2.setColor(new Color(248, 113, 113));
                g2.setStroke(new BasicStroke(1.8f));
                g2.drawRoundRect(fistX - pw / 2, py, pw, ph, 6, 6);
            }
        }

        int rElbow = doble ? 24 : 30;
        g2.setColor(new Color(30, 41, 59));
        g2.fillOval(elbowX - rElbow, elbowY - rElbow, rElbow * 2, rElbow * 2);
        g2.setColor(borde);
        g2.setStroke(new BasicStroke(3.5f));
        g2.drawOval(elbowX - rElbow, elbowY - rElbow, rElbow * 2, rElbow * 2);
        g2.setColor(new Color(252, 165, 165));
        g2.fillOval(elbowX - rElbow / 2 + 2, elbowY - rElbow / 2 + 2, rElbow - 4, rElbow - 4);

        g2.setPaint(new RadialGradientPaint(fistX - rFist * 0.25f, fistY - rFist * 0.25f, rFist * 1.45f,
                new float[]{0f, 0.45f, 1f},
                new Color[]{new Color(254, 226, 226), new Color(239, 68, 68), new Color(127, 29, 29)}));
        g2.fillOval(fistX - rFist, fistY - rFist, rFist * 2, rFist * 2);
        g2.setPaint(null);
        g2.setColor(Color.WHITE);
        g2.setStroke(new BasicStroke(3f));
        g2.drawOval(fistX - rFist, fistY - rFist, rFist * 2, rFist * 2);
        g2.setColor(new Color(254, 202, 202));
        g2.setStroke(new BasicStroke(2f));
        g2.drawOval(fistX - rFist + 10, fistY - rFist + 10, (rFist - 10) * 2, (rFist - 10) * 2);

        if (cargandoEsteLado) {
            int pulsoR = (int) (rFist + 10 + (1.0 - (tick % 14) / 14.0) * 26);
            g2.setColor(new Color(255, 204, 21, 160));
            g2.setStroke(new BasicStroke(3f));
            g2.drawOval(fistX - pulsoR, fistY - pulsoR, pulsoR * 2, pulsoR * 2);
            g2.setColor(Color.WHITE);
            for (int k = 0; k < 4; k++) {
                double ang = tick * 0.22 + k * Math.PI / 2;
                int sx1 = fistX + (int) (Math.cos(ang) * (rFist + 2));
                int sy1 = fistY + (int) (Math.sin(ang) * (rFist + 2));
                int sx2 = fistX + (int) (Math.cos(ang) * (rFist + 16 + cargaProg * 14));
                int sy2 = fistY + (int) (Math.sin(ang) * (rFist + 16 + cargaProg * 14));
                g2.drawLine(sx1, sy1, sx2, sy2);
            }
        }
        g2.setStroke(new BasicStroke(1f));
    }
    private void dibujarRayoCentral(Graphics2D g2, int y, boolean alerta, boolean activo) {
        int zx = WIDTH / 2 - 76;
        if (alerta) {
            g2.setColor(new Color(255, 60, 40, (tick / 4) % 2 == 0 ? 75 : 35));
            g2.fillRect(zx, y + 20, 152, HEIGHT - y - 20);
            g2.setColor(ROJO);
            g2.drawRect(zx, y + 20, 152, HEIGHT - y - 20);
            g2.setFont(new Font("Monospaced", Font.BOLD, 34));
            g2.setColor(AMARILLO);
            g2.drawString("!", WIDTH / 2 - 10, HEIGHT / 2);
        } else if (activo) {
            g2.setColor(new Color(255, 110, 60, 175));
            g2.fillRect(zx, y + 18, 152, HEIGHT - y - 18);
            g2.setColor(new Color(255, 240, 210, 225));
            g2.fillRect(WIDTH / 2 - 36, y + 18, 72, HEIGHT - y - 18);
        }
    }
    private void dibujarZonaAlerta(Graphics2D g2, int y, int zonaX, int zonaW, boolean activo) {
        int zx = zonaX - zonaW / 2;
        int alpha = activo ? 95 : ((tick / 4) % 2 == 0 ? 85 : 35);
        g2.setColor(new Color(255, 45, 55, alpha));
        g2.fillRect(zx, y + 20, zonaW, HEIGHT - y - 20);
        g2.setColor(ROJO);
        g2.setStroke(new BasicStroke(2f));
        g2.drawRect(zx, y + 20, zonaW, HEIGHT - y - 20);
        g2.setStroke(new BasicStroke(1f));
        int sy = HEIGHT / 2;
        poly(g2, ROJO, zonaX, sy, 1.0, 0, -26, -24, 18, 24, 18);
        g2.setFont(new Font("Monospaced", Font.BOLD, 28));
        g2.setColor(Color.WHITE);
        g2.drawString("!", zonaX - 8, sy + 13);
    }
    private void dibujarArmaLateral(Graphics2D g2, int ax, int ay, Color c, boolean recargando) {
        g2.setColor(recargando ? AMARILLO : c.darker());
        g2.fillRoundRect(ax - 9, ay - 10, 18, 22, 6, 6);
        g2.setColor(Color.DARK_GRAY);
        g2.fillRect(ax - 3, ay + 10, 6, 10);
        g2.setColor(Color.WHITE);
        g2.drawRoundRect(ax - 9, ay - 10, 18, 22, 6, 6);
    }
    private void dibujarTorreta(Graphics2D g2, int tx, int ty, int hp, int max) {
        if (hp <= 0) {
            g2.setColor(new Color(70, 70, 70));
            g2.fillRect(tx - 12, ty - 4, 24, 12);
            return;
        }
        g2.setColor(new Color(180, 60, 60));
        g2.fillRoundRect(tx - 14, ty - 14, 28, 28, 8, 8);
        g2.setColor(Color.DARK_GRAY);
        g2.fillRect(tx - 4, ty + 6, 8, 14);
        g2.setColor(Color.WHITE);
        g2.drawRoundRect(tx - 14, ty - 14, 28, 28, 8, 8);
        g2.setColor(Color.BLACK);
        g2.fillRect(tx - 12, ty - 22, 24, 5);
        g2.setColor(ROJO);
        g2.fillRect(tx - 12, ty - 22, (int) (24.0 * hp / max), 5);
    }
    // ---------------------------------------------------------------- Utilidades de dibujo
    private void dibujarPanel(Graphics2D g2, int x, int y, int w, int h, Color borde) {
        g2.setColor(new Color(8, 12, 30, 215));
        g2.fillRoundRect(x, y, w, h, 14, 14);
        g2.setColor(borde);
        g2.setStroke(new BasicStroke(2f));
        g2.drawRoundRect(x, y, w, h, 14, 14);
        g2.setStroke(new BasicStroke(1f));
    }
    private void drawCentered(Graphics2D g2, String texto, int y, Font f, Color c) {
        g2.setFont(f);
        g2.setColor(c);
        FontMetrics fm = g2.getFontMetrics();
        g2.drawString(texto, (WIDTH - fm.stringWidth(texto)) / 2, y);
    }
    // ================================================================ TECLADO
    @Override
    public void keyPressed(KeyEvent e) {
        int code = e.getKeyCode();
        if (code == KeyEvent.VK_LEFT || code == KeyEvent.VK_A) leftPressed = true;
        if (code == KeyEvent.VK_RIGHT || code == KeyEvent.VK_D) rightPressed = true;
        if (code == KeyEvent.VK_UP || code == KeyEvent.VK_W) upPressed = true;
        if (code == KeyEvent.VK_DOWN || code == KeyEvent.VK_S) downPressed = true;
        if (code == KeyEvent.VK_SPACE) spacePressed = true;
        boolean arriba = (code == KeyEvent.VK_UP || code == KeyEvent.VK_W);
        boolean abajo = (code == KeyEvent.VK_DOWN || code == KeyEvent.VK_S);
        boolean izq = (code == KeyEvent.VK_LEFT || code == KeyEvent.VK_A);
        boolean der = (code == KeyEvent.VK_RIGHT || code == KeyEvent.VK_D);
        boolean aceptar = (code == KeyEvent.VK_ENTER || code == KeyEvent.VK_SPACE);
        switch (estado) {
            case MENU:
                if (arriba) menuSel = (menuSel + menuOpc.length - 1) % menuOpc.length;
                if (abajo) menuSel = (menuSel + 1) % menuOpc.length;
                if (aceptar) {
                    switch (menuSel) {
                        case 0: estado = Estado.SELECCION; break;
                        case 1: estado = Estado.TIENDA; tiendaSel = 0; break;
                        case 2: estado = Estado.RANKING; break;
                        default: System.exit(0);
                    }
                }
                break;
            case NOMBRE:
                if (code == KeyEvent.VK_BACK_SPACE && nombre.length() > 0) nombre.deleteCharAt(nombre.length() - 1);
                if (code == KeyEvent.VK_ENTER && nombre.length() > 0) {
                    finalizarPartida();
                    estado = Estado.GAME_OVER;
                }
                if (code == KeyEvent.VK_ESCAPE) {
                    guardarProgreso();
                    estado = Estado.GAME_OVER;
                }
                break;
            case SELECCION:
                if (izq) naveSel = (naveSel + 2) % 3;
                if (der) naveSel = (naveSel + 1) % 3;
                if (aceptar) {
                    nave = TipoNave.values()[naveSel];
                    guardarProgreso();
                    startNewGame();
                }
                if (code == KeyEvent.VK_ESCAPE) estado = Estado.MENU;
                break;
            case TIENDA:
                if (arriba) tiendaSel = (tiendaSel + 4) % 5;
                if (abajo) tiendaSel = (tiendaSel + 1) % 5;
                if (izq) {
                    naveSel = (naveSel + 2) % 3;
                    nave = TipoNave.values()[naveSel];
                }
                if (der) {
                    naveSel = (naveSel + 1) % 3;
                    nave = TipoNave.values()[naveSel];
                }
                if (aceptar) comprar();
                if (code == KeyEvent.VK_ESCAPE) estado = Estado.MENU;
                break;
            case RANKING:
                if (code == KeyEvent.VK_ESCAPE || code == KeyEvent.VK_ENTER) estado = Estado.MENU;
                break;
            case JUGANDO:
                if (code == KeyEvent.VK_F) autoFire = !autoFire;
                if (code == KeyEvent.VK_P || code == KeyEvent.VK_ESCAPE) estado = Estado.PAUSA;
                break;
            case PAUSA:
                if (code == KeyEvent.VK_P || code == KeyEvent.VK_ESCAPE) estado = Estado.JUGANDO;
                if (code == KeyEvent.VK_M) {
                    guardarProgreso();
                    estado = Estado.MENU;
                }
                break;
            case GAME_OVER:
                if (code == KeyEvent.VK_R) startNewGame();
                if (code == KeyEvent.VK_T) { estado = Estado.TIENDA; tiendaSel = 0; }
                if (code == KeyEvent.VK_K) estado = Estado.RANKING;
                if (code == KeyEvent.VK_M || code == KeyEvent.VK_ENTER) estado = Estado.MENU;
                break;
            default:
                break;
        }
    }
    @Override
    public void keyReleased(KeyEvent e) {
        int code = e.getKeyCode();
        if (code == KeyEvent.VK_LEFT || code == KeyEvent.VK_A) leftPressed = false;
        if (code == KeyEvent.VK_RIGHT || code == KeyEvent.VK_D) rightPressed = false;
        if (code == KeyEvent.VK_UP || code == KeyEvent.VK_W) upPressed = false;
        if (code == KeyEvent.VK_DOWN || code == KeyEvent.VK_S) downPressed = false;
        if (code == KeyEvent.VK_SPACE) spacePressed = false;
    }
    @Override
    public void keyTyped(KeyEvent e) {
        if (estado == Estado.NOMBRE) {
            char c = e.getKeyChar();
            if (Character.isLetterOrDigit(c) && nombre.length() < 10) {
                nombre.append(Character.toUpperCase(c));
            }
        }
    }
    // ================================================================ CLASES AUXILIARES
    private static class Star {
        int x, y, speed;
        Star(int x, int y, int speed) { this.x = x; this.y = y; this.speed = speed; }
    }
    private static class Bullet {
        double x, y, vx, vy;
        Color color;
        int dmg;
        boolean homing = false;
        String label = null;
        Bullet(double x, double y, double vx, double vy, Color color, int dmg) {
            this.x = x; this.y = y; this.vx = vx; this.vy = vy; this.color = color; this.dmg = dmg;
        }
    }
    private static class Enemy {
        double x, y, diveVx, diveVy;
        int type, hp, fase;
        boolean diving = false;
        boolean claudeBot = false;
        Enemy(double x, double y, int type, int hp, int fase) {
            this.x = x; this.y = y; this.type = type; this.hp = hp; this.fase = fase;
        }
        Color getColor() {
            if (claudeBot) return NARANJA_CLAUDE;
            if (type == 2) return (hp >= 2) ? TURQ : AZUL;
            if (type == 1) return ROJO;
            return AMARILLO;
        }
    }
    private static class PowerUp {
        double x, y;
        String kind;
        PowerUp(double x, double y, String kind) { this.x = x; this.y = y; this.kind = kind; }
        Color getColor() {
            switch (kind) {
                case "D": return ROJO;
                case "R": return TURQ;
                case "S": return AZUL;
                case "W": return AMARILLO;
                default:  return Color.WHITE;
            }
        }
    }
    private static class Particle {
        double x, y, vx, vy;
        Color color;
        int life;
        String label = null;
        Particle(double x, double y, double vx, double vy, Color color, int life) {
            this.x = x; this.y = y; this.vx = vx; this.vy = vy; this.color = color; this.life = life;
        }
    }
    private static class Boss {
        double x, y, vx, ang = 0, armY = 125;
        int hp, maxHp, tipo, cd = 55, fase = 0, timer = 0, subTimer = 0, nextSpecial = 0;
        int ammo, maxAmmo, reloadTicks = 0;
        int zonaX = WIDTH / 2, zonaW = WIDTH / 3, armSide = -1, lastArmSide = -99;
        int turretL, turretR, turretMax;
        int rouletteSpinTicks = 0, rouletteChoice = 0;
        int shotgunTicks = 0, shotgunSide = 0, buffBannerTicks = 0;
        String buffText = "";
        Boss(double x, double y, int maxHp, int tipo, int turretMax) {
            this.x = x; this.y = y; this.hp = maxHp; this.maxHp = maxHp; this.tipo = tipo;
            this.turretMax = turretMax; this.turretL = turretMax; this.turretR = turretMax;
            this.maxAmmo = (tipo == 2) ? 96 : 24;
            this.ammo = this.maxAmmo;
            this.vx = (tipo == 1) ? 1.5 : (tipo == 2 ? 2.2 : (tipo == 3 ? 1.8 : 2.1));
        }
    }
    private static class Registro {
        String nombre;
        int puntos;
        Registro(String nombre, int puntos) { this.nombre = nombre; this.puntos = puntos; }
    }
    // ================================================================ MAIN
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("IA space — Java");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setResizable(false);
            IA_retro juego = new IA_retro();
            frame.add(juego);
            frame.pack();
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
            juego.requestFocusInWindow();
        });
    }
}