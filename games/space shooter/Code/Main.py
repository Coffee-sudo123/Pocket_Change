# Imports and Basics 
import pygame
from random import randint, uniform
import time

pygame.init()
screen_width, screen_height = 1100, 640
screen = pygame.display.set_mode((screen_width, screen_height))
pygame.display.set_caption("Space Shooter")
      
# Classes and Functions
class Player(pygame.sprite.Sprite):
    def __init__(self, group):
        super().__init__(group)
        self.image = pygame.image.load("Pygame games/space shooter/images/player.png").convert_alpha()
        self.rect = self.image.get_frect(center = (screen_width/2,screen_height/2))
        
        # Movement
        self.direction = pygame.math.Vector2(0,0)
        self.speed = 300
        self.fade_right = 0
        self.fade_up = 0
        self.fade_left = 0
        self.fade_down = 0
        self.fade1 = 0
        self.fade2 = 0
        self.fade3 = 0
        self.fade4 = 0

        # Quadrants used
        #        |
        #   1    |    2 
        # -----------------
        #   4    |    3
        #        |
        
        #Timer - Laser
        self.can_shoot = True
        self.laser_shoot_time = 0
        self.cooldown_duration = 0.259 * 1000
        
    def laser_timer(self):
        if not self.can_shoot:
            current_time = pygame.time.get_ticks()
            if current_time - self.laser_shoot_time >= self.cooldown_duration:
                self.can_shoot = True
                
                
    def Accelerate(self):
        keys = pygame.key.get_pressed()
        if keys[pygame.K_RIGHT] or keys[pygame.K_LEFT] or keys[pygame.K_UP] or keys[pygame.K_DOWN] or keys[pygame.K_w] or keys[pygame.K_a] or keys[pygame.K_s] or keys[pygame.K_d]:
            self.speed += 1
        else:
            self.speed = 300
        if (keys[pygame.K_RIGHT] or  keys[pygame.K_d]) and (keys[pygame.K_LEFT] or keys[pygame.K_a]):
            self.speed = 300
        if (keys[pygame.K_UP] or keys[pygame.K_w]) and (keys[pygame.K_DOWN] or keys[pygame.K_s]):
            self.speed = 300
            
    def Deaccelerate(self):
        keys = pygame.key.get_pressed()
        done_keys = pygame.key.get_just_released()
        if done_keys[pygame.K_RIGHT] or done_keys[pygame.K_d]:
            self.fade_right = 0.75 
        if done_keys[pygame.K_UP] or done_keys[pygame.K_w]:
            self.fade_up = -0.75    
        if done_keys[pygame.K_LEFT] or done_keys[pygame.K_a]:
            self.fade_left = -0.75
        if done_keys[pygame.K_DOWN] or done_keys[pygame.K_s]:
            self.fade_down = 0.75
          
        if self.fade_right > 0:
            self.rect.right += self.fade_right
            self.fade_right -= 0.007
        if self.fade_left < 0:
            self.rect.left += self.fade_left
            self.fade_left += 0.007
        if self.fade_up < 0:
            self.rect.top += self.fade_up
            self.fade_up += 0.007
        if self.fade_down > 0:
            self.rect.top += self.fade_down
            self.fade_down -= 0.007
        if self.fade_left < 0 and self.fade_up < 0:
            self.fade_left = 0
            self.fade_up = 0
            self.fade1 = 0.75
        if self.fade_right > 0 and self.fade_up < 0:
            self.fade_right = 0
            self.fade_up = 0 
            self.fade2 = 0.75
        if self.fade_left < 0 and self.fade_down > 0:
            self.fade_down = 0
            self.fade_left = 0
            self.fade4 = 0.75
        if self.fade_right > 0 and self.fade_down > 0:
            self.fade_down = 0
            self.fade_right = 0 
            self.fade3 = 0.75
          
        if self.fade1 > 0:
            self.rect.x -= self.fade1
            self.rect.y -= self.fade1
            self.fade1 -= 0.007
        if self.fade2 > 0:
            self.rect.x += self.fade2
            self.rect.y -= self.fade2
            self.fade2 -= 0.007
        if self.fade3 > 0:
            self.rect.x += self.fade3
            self.rect.y += self.fade3
            self.fade3 -= 0.007
        if self.fade4 > 0:
            self.rect.x -= self.fade4
            self.rect.y += self.fade4
            self.fade4 -= 0.007
        
    def update(self, dt):
        keys = pygame.key.get_pressed()
        recent_keys = pygame.key.get_just_pressed()
        self.direction.x = int(keys[pygame.K_RIGHT] or keys[pygame.K_d]) - int(keys[pygame.K_LEFT] or keys[pygame.K_a])
        self.direction.y = int(keys[pygame.K_DOWN] or keys[pygame.K_s]) - int(keys[pygame.K_UP] or keys[pygame.K_w])
        self.Accelerate()
        self.Deaccelerate()
        
        # Output
        self.direction = self.direction.normalize() if self.direction else self.direction
        self.rect.center += self.direction * self.speed * dt
        if self.rect.left < 0:
            self.rect.left = 0
        if self.rect.right > screen_width:
            self.rect.right = screen_width
        if self.rect.top < 0:
            self.rect.top = 0
        if self.rect.bottom > screen_height:
            self.rect.bottom = screen_height
        if recent_keys[pygame.K_SPACE] and self.can_shoot:
            Laser((all_sprites,laser_sprites), laser_surf, self.rect.midtop)
            laser_sound.play()
            self.can_shoot = False
            self.laser_shoot_time = pygame.time.get_ticks()
        self.laser_timer()

class Star(pygame.sprite.Sprite):
    def __init__(self, group, surf):
        super().__init__(group)
        self.image = surf
        self.rect = self.image.get_frect(center = (randint(20, screen_width - 20),randint(20, screen_height - 20)))
        
class Laser(pygame.sprite.Sprite):
    def __init__(self, groups, surf, pos):
        super().__init__(groups)
        self.image = surf
        self.rect = laser_surf.get_frect(midbottom = pos)
        self.speed = 750
        
    def update(self, dt):
        self.rect.centery -= self.speed * dt
        if self.rect.bottom < -10:
            self.kill()

class Meteor(pygame.sprite.Sprite):
    def __init__(self, groups, surf, pos):
        super().__init__(groups)
        self.original_surface = surf
        self.image = surf
        self.rect = meteor_surf.get_frect(midtop = pos)
        self.speed = randint(400,600)
        self.direction = pygame.Vector2(uniform(-0.5,0.5),1)
        self.rotation_speed = randint(20,50)
        self.rotation = 0
        
    def update(self, dt):
        self.rect.center += self.direction * self.speed * dt
        if self.rect.top > screen_height + 20:
            self.kill()
        self.rotation += self.rotation_speed * dt
        self.image = pygame.transform.rotozoom(self.original_surface, self.rotation, 1 )
        self.rect = self.image.get_frect(center = self.rect.center)

class AnimatedExplosion(pygame.sprite.Sprite):
    def __init__(self, groups, frames, pos):
        super().__init__(groups)
        self.frames = frames
        self.frames_index = 0
        self.image = frames[self.frames_index]
        self.rect = self.image.get_frect(center = pos)
        
    def update(self, dt):
        self.frames_index += 20 * dt
        if self.frames_index < len(self.frames):
            self.image = self.frames[int(self.frames_index) % len(self.frames)]
        else:
            self.kill()

def collisions():
    global running
    collision_sprites = pygame.sprite.spritecollide(player, meteor_sprites, True, pygame.sprite.collide_mask)
    if collision_sprites:
        running = False
        
    for laser in laser_sprites:
        laser_collide = pygame.sprite.spritecollide(laser, meteor_sprites, True)
        if laser_collide:
            laser.kill()
            AnimatedExplosion(all_sprites, explosion_frames, laser.rect.midtop)
            explosion_sound.play()

def display_score():
    current_time = pygame.time.get_ticks() // 200
    text_surf = font.render(str(current_time), True, (240, 240, 240))
    text_rect = text_surf.get_frect(midbottom = (screen_width/2,screen_height-50)) 
    screen.blit(text_surf, text_rect)
    pygame.draw.rect(screen, (240, 240, 240), text_rect.inflate(20,10).move(0,-8),5,10)
    return current_time

# Imports
star_surf = pygame.image.load("Pygame games/space shooter/images/star.png").convert_alpha()
laser_surf = pygame.image.load("Pygame games/space shooter/images/laser.png").convert_alpha()
meteor_surf = pygame.image.load("Pygame games/space shooter/images/meteor.png").convert_alpha()
font = pygame.font.Font("Pygame games/space shooter/images/Oxanium-Bold.ttf", 35)
explosion_frames = [pygame.image.load(f"Pygame games/space shooter/images/explosion/{i}.png").convert_alpha() for i in range(21)]
laser_sound = pygame.mixer.Sound("Pygame games/space shooter/audio/laser.wav")
laser_sound.set_volume(0.1)
explosion_sound = pygame.mixer.Sound("Pygame games/space shooter/audio/explosion.wav")
explosion_sound.set_volume(0.3)
game_music = pygame.mixer.Sound("Pygame games/space shooter/audio/game_music.wav")   
game_music.set_volume(0.1)
game_music.play(loops = -1)  
  
#sprites
all_sprites = pygame.sprite.Group()
meteor_sprites = pygame.sprite.Group()
laser_sprites = pygame.sprite.Group()
for i in range(20):
    Star(all_sprites, star_surf)
player = Player(all_sprites)

# Variable Stuff
clock = pygame.time.Clock()
running = True
meteor_event = pygame.event.custom_type()
pygame.time.set_timer(meteor_event, 400)

global score
# MAIN
while running:
    dt = clock.tick() / 1000
    
    # Closing
    for event in pygame.event.get():
        if event.type == pygame.QUIT:
            running = False
        if event.type == meteor_event:
            x,y = randint(0, screen_width), -100
            Meteor((all_sprites, meteor_sprites), meteor_surf, (x,y))
    
    #Drawing
    collisions()
    all_sprites.update(dt)   
    screen.fill("#3a2e3f")
    score = display_score()
    all_sprites.draw(screen)
    pygame.display.update()

print(score)
pygame.quit()   