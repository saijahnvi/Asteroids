import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.util.HashSet;
import java.util.Set;
import java.awt.geom.Path2D;
import java.util.Random;
import java.util.ArrayList;
import java.util.List;
import javax.sound.sampled.*;
import java.net.URL;
import java.util.Map;
import java.util.HashMap;

class SoundManager {
    private static final Map<String, Clip> soundClips = new HashMap<>();

    public static void loadSound(String name, String resourcePath) {
        try {
            URL url = SoundManager.class.getResource(resourcePath);
            if (url == null) {
                System.err.println("Could not find audio file: " + resourcePath);
                return;
            }
            AudioInputStream audioStream = AudioSystem.getAudioInputStream(url);
            Clip clip = AudioSystem.getClip();
            clip.open(audioStream);
            soundClips.put(name, clip);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void play(String name) {
        Clip clip = soundClips.get(name);
        if (clip != null) {
            if (clip.isRunning()) {
                clip.stop();
            }
            clip.setFramePosition(0);
            clip.start();
        }
    }

    public static void loop(String name) {
        Clip clip = soundClips.get(name);
        if (clip != null) {
            if (!clip.isRunning()) {
                clip.setFramePosition(0);
                clip.loop(Clip.LOOP_CONTINUOUSLY);
            }
        }
    }

    public static void stop(String name) {
        Clip clip = soundClips.get(name);
        if (clip != null && clip.isRunning()) {
            clip.stop();
        }
    }
}

class Bullet {
    private double x, y;
    private double vx, vy;
    private int lifeTimer = 0;
    private final int MAX_LIFE = 60;

    public Bullet(double startX, double startY, double angle) {
        this.x = startX;
        this.y = startY;
        double bulletSpeed = 8.0;
        this.vx = Math.cos(angle) * bulletSpeed;
        this.vy = Math.sin(angle) * bulletSpeed;
    }

    public void update(int screenWidth, int screenHeight) {
        x += vx;
        y += vy;
        lifeTimer++;
        
        // Screen wrapping for bullets
        if (x < 0) x = screenWidth;
        if (x > screenWidth) x = 0;
        if (y < 0) y = screenHeight;
        if (y > screenHeight) y = 0;
    }

    public void draw(Graphics2D g2d) {
        g2d.setColor(Color.WHITE);
        g2d.fillOval((int)(x - 2), (int)(y - 2), 4, 4);
    }

    public boolean isExpired() {
        return lifeTimer >= MAX_LIFE;
    }

    public double getX() { return x; }
    public double getY() { return y; }
}

class Asteroid {
    public enum Size { LARGE, MEDIUM, SMALL }
    
    private double x, y;
    private double vx, vy;
    private Size size;
    private double radius;
    private int[] baseOffsets;
    private int numVertices = 10;
    
    private static final Random random = new Random();

    public Asteroid(double x, double y, Size size) {
        this.x = x;
        this.y = y;
        this.size = size;
        
        switch (size) {
            case LARGE:
                radius = 60;
                setRandomVelocity(1.0);
                break;
            case MEDIUM:
                radius = 40;
                setRandomVelocity(1.0);
                break;
            case SMALL:
                radius = 10;
                setRandomVelocity(3.0);
                break;
        }
        
        baseOffsets = new int[numVertices];
        for (int i = 0; i < numVertices; i++) {
            baseOffsets[i] = (int)(radius * (0.8 + random.nextDouble() * 0.4));
        }
    }

    private void setRandomVelocity(double speedFactor) {
        double angle = random.nextDouble() * 2 * Math.PI;
        double speed = (0.5 + random.nextDouble() * 2.0) / speedFactor;
        vx = Math.cos(angle) * speed;
        vy = Math.sin(angle) * speed;
    }

    public void update(int screenWidth, int screenHeight) {
        x += vx;
        y += vy;

        if (x < -radius) x = screenWidth + radius;
        if (x > screenWidth + radius) x = -radius;
        if (y < -radius) y = screenHeight + radius;
        if (y > screenHeight + radius) y = -radius;
    }

    public void draw(Graphics2D g2d) {
        g2d.setColor(Color.WHITE);
        Path2D.Double path = new Path2D.Double();

        for (int i = 0; i < numVertices; i++) {
            double angle = i * (2 * Math.PI / numVertices);
            double r = baseOffsets[i];
            double px = x + Math.cos(angle) * r;
            double py = y + Math.sin(angle) * r;

            if (i == 0) path.moveTo(px, py);
            else path.lineTo(px, py);
        }
        path.closePath();
        g2d.draw(path);
    }

    public double getX() { return x; }
    public double getY() { return y; }
    public double getRadius() { return radius; }
    public Size getSize() { return size; }
}

public class AsteroidsGame extends JFrame {
    public AsteroidsGame() {
        setTitle("Asteroids - Java Swing");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setResizable(false);
        
        GameCanvas canvas = new GameCanvas();
        add(canvas);
        pack();
        
        setLocationRelativeTo(null);
        setVisible(true);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(AsteroidsGame::new);
    }
}

class GameCanvas extends JPanel implements ActionListener {
    private final int WIDTH = 800;
    private final int HEIGHT = 600;
    private Timer gameTimer;
    
    // Ship properties
    private double shipX = WIDTH / 2.0;
    private double shipY = HEIGHT / 2.0;
    private double shipAngle = 0.0;
    private double velocityX = 0.0; 
    private double velocityY = 0.0;
    
    // Game collections & state
    private List<Asteroid> asteroids = new ArrayList<>();
    private List<Bullet> bullets = new ArrayList<>();
    private final Set<Integer> activeKeys = new HashSet<>();
    
    private int score = 0;
    private int lives = 3;
    private boolean isGameOver = false;

    public GameCanvas() {
        setPreferredSize(new Dimension(WIDTH, HEIGHT));
        setBackground(Color.BLACK);
        setFocusable(true);
        
        // Load sounds safely inside constructor
        SoundManager.loadSound("laser", "/res/laser.wav");
        SoundManager.loadSound("explosion", "/res/explosion.wav");
     

        // Key listener for smooth input & actions
        addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                activeKeys.add(e.getKeyCode());
                
                // Fire bullet if playing
                if (!isGameOver && e.getKeyCode() == KeyEvent.VK_SPACE) {
                    fireBullet();
                }
                
                // Restart game on Enter key if Game Over
                if (isGameOver && e.getKeyCode() == KeyEvent.VK_ENTER) {
                    resetGame();
                }
            }
            
            @Override
            public void keyReleased(KeyEvent e) {
                activeKeys.remove(e.getKeyCode());
            }
        });

        // Spawn initial wave of asteroids
        spawnInitialWave(6, WIDTH, HEIGHT);

        // 60 FPS Game Loop Timer (~16ms per frame)
        gameTimer = new Timer(16, this);
        gameTimer.start();
    }

    private void fireBullet() {
        double tipOffset = 12.0;
        double spawnX = shipX + Math.cos(shipAngle) * tipOffset;
        double spawnY = shipY + Math.sin(shipAngle) * tipOffset;
        
        bullets.add(new Bullet(spawnX, spawnY, shipAngle));
        SoundManager.play("laser");
    }

    private void spawnInitialWave(int count, int screenWidth, int screenHeight) {
        asteroids.clear();
        for (int i = 0; i < count; i++) {
            double spawnX, spawnY;
            do {
                spawnX = Math.random() * screenWidth;
                spawnY = Math.random() * screenHeight;
            } while (Math.hypot(spawnX - screenWidth / 2.0, spawnY - screenHeight / 2.0) < 150);

            asteroids.add(new Asteroid(spawnX, spawnY, Asteroid.Size.LARGE));
        }
    }

    private void resetGame() {
        score = 0;
        lives = 3;
        isGameOver = false;
        shipX = WIDTH / 2.0;
        shipY = HEIGHT / 2.0;
        shipAngle = 0.0;
        velocityX = 0.0;
        velocityY = 0.0;
        bullets.clear();
        spawnInitialWave(6, WIDTH, HEIGHT);
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        if (!isGameOver) {
            updateGame();
        }
        repaint();
    }

    private void updateGame() {
        // Handle Rotation
        if (activeKeys.contains(KeyEvent.VK_LEFT)) {
            shipAngle -= 0.05;
        }
        if (activeKeys.contains(KeyEvent.VK_RIGHT)) {
            shipAngle += 0.05;
        }

        // Handle Thrust & Sound
        if (activeKeys.contains(KeyEvent.VK_UP)) {
            double thrust = 0.15;
            velocityX += Math.cos(shipAngle) * thrust;
            velocityY += Math.sin(shipAngle) * thrust;
            
        } 
        // Apply friction/drag
        velocityX *= 0.99;
        velocityY *= 0.99;

        // Update ship position
        shipX += velocityX;
        shipY += velocityY;

        // Screen Wrapping for ship
        if (shipX < 0) shipX = WIDTH;
        if (shipX > WIDTH) shipX = 0;
        if (shipY < 0) shipY = HEIGHT;
        if (shipY > HEIGHT) shipY = 0;

        // Update all asteroids
        for (Asteroid a : asteroids) {
            a.update(WIDTH, HEIGHT);
        }

        // Update bullets and remove expired ones
        bullets.removeIf(Bullet::isExpired);
        for (Bullet b : bullets) {
            b.update(WIDTH, HEIGHT);
        }
        
        checkCollisions();
        checkShipCollisions();
    }

    private void checkCollisions() {
        List<Bullet> bulletsToRemove = new ArrayList<>();
        List<Asteroid> asteroidsToRemove = new ArrayList<>();
        List<Asteroid> asteroidsToAdd = new ArrayList<>();

        for (Bullet b : bullets) {
            for (Asteroid a : asteroids) {
                double dx = b.getX() - a.getX();
                double dy = b.getY() - a.getY();
                double distanceSq = (dx * dx) + (dy * dy);
                double radiusSq = a.getRadius() * a.getRadius();

                if (distanceSq < radiusSq) {
                    bulletsToRemove.add(b);
                    asteroidsToRemove.add(a);
                    SoundManager.play("explosion");

                    if (a.getSize() == Asteroid.Size.LARGE) {
                        score += 20;
                        asteroidsToAdd.add(new Asteroid(a.getX(), a.getY(), Asteroid.Size.MEDIUM));
                        asteroidsToAdd.add(new Asteroid(a.getX(), a.getY(), Asteroid.Size.MEDIUM));
                    } else if (a.getSize() == Asteroid.Size.MEDIUM) {
                        score += 50;
                        asteroidsToAdd.add(new Asteroid(a.getX(), a.getY(), Asteroid.Size.SMALL));
                        asteroidsToAdd.add(new Asteroid(a.getX(), a.getY(), Asteroid.Size.SMALL));
                    } else {
                        score += 100;
                    }
                    break;
                }
            }
        }

        bullets.removeAll(bulletsToRemove);
        asteroids.removeAll(asteroidsToRemove);
        asteroids.addAll(asteroidsToAdd);

        if (asteroids.isEmpty()) {
            spawnInitialWave(6, WIDTH, HEIGHT);
        }
    }

    private void checkShipCollisions() {
        if (isGameOver) return;

        double shipRadius = 12.0;
        List<Asteroid> asteroidsToAdd = new ArrayList<>();

        for (Asteroid a : asteroids) {
            double dx = shipX - a.getX();
            double dy = shipY - a.getY();
            double distanceSq = (dx * dx) + (dy * dy);
            
            double combinedRadii = shipRadius + a.getRadius();
            double collisionThresholdSq = combinedRadii * combinedRadii;

            if (distanceSq < collisionThresholdSq) {
                lives--;
                SoundManager.play("explosion");
                
                if (a.getSize() == Asteroid.Size.LARGE) {
                    asteroidsToAdd.add(new Asteroid(a.getX(), a.getY(), Asteroid.Size.MEDIUM));
                    asteroidsToAdd.add(new Asteroid(a.getX(), a.getY(), Asteroid.Size.MEDIUM));
                } else if (a.getSize() == Asteroid.Size.MEDIUM) {
                    asteroidsToAdd.add(new Asteroid(a.getX(), a.getY(), Asteroid.Size.SMALL));
                    asteroidsToAdd.add(new Asteroid(a.getX(), a.getY(), Asteroid.Size.SMALL));
                } 
                
                if (lives <= 0) {
                    isGameOver = true;
                   
                } else {
                    respawnShip();
                }
                break;
            }
        }
        asteroids.addAll(asteroidsToAdd);
    }

    private void respawnShip() {
        shipX = WIDTH / 2.0;
        shipY = HEIGHT / 2.0;
        shipAngle = 0.0;
        velocityX = 0.0;
        velocityY = 0.0;
        asteroids.removeIf(a -> Math.hypot(a.getX() - shipX, a.getY() - shipY) < 100);
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2d = (Graphics2D) g;
        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        // Draw Asteroids
        for (Asteroid a : asteroids) {
            a.draw(g2d);
        }

        // Draw Bullets
        for (Bullet b : bullets) {
            b.draw(g2d);
        }

        // Draw HUD (Score & Lives)
        g2d.setColor(Color.WHITE);
        g2d.setFont(new Font("Monospaced", Font.BOLD, 18));
        g2d.drawString("SCORE: " + score, 20, 30);
        g2d.drawString("LIVES: " + lives, 20, 55);

        // Draw Ship (if not game over)
        if (!isGameOver) {
            java.awt.geom.AffineTransform oldTransform = g2d.getTransform();
            g2d.translate(shipX, shipY);
            g2d.rotate(shipAngle);
            
            int[] xPoints = {12, -10, -6, -10};
            int[] yPoints = {0, -8, 0, 8};
            g2d.drawPolygon(xPoints, yPoints, 4);
            
            g2d.setTransform(oldTransform);
        }

        // Draw Game Over Overlay
        if (isGameOver) {
            g2d.setFont(new Font("Monospaced", Font.BOLD, 36));
            FontMetrics fm = g2d.getFontMetrics();
            String msg = "GAME OVER";
            g2d.drawString(msg, (WIDTH - fm.stringWidth(msg)) / 2, HEIGHT / 2 - 20);
            
            g2d.setFont(new Font("Monospaced", Font.PLAIN, 18));
            String subMsg = "PRESS [ENTER] TO RESTART";
            FontMetrics fmSub = g2d.getFontMetrics();
            g2d.drawString(subMsg, (WIDTH - fmSub.stringWidth(subMsg)) / 2, HEIGHT / 2 + 25);
        }
    }
}