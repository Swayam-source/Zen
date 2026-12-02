package blend

import (
	"encoding/json"
	"errors"
	"os"
	"path/filepath"
	"strings"
	"sync"
	"time"

	"github.com/KabirSinghBhatia/BitChord/backend/clock"
	"github.com/KabirSinghBhatia/BitChord/backend/codes"
)

var (
	ErrNotFound       = errors.New("blend_not_found")
	ErrInvalidProfile = errors.New("invalid_profile")
)

const roomTTLMs = int64(30 * 24 * time.Hour / time.Millisecond)

type TrackSeed struct {
	VideoID     string `json:"videoId"`
	Title       string `json:"title"`
	Artist      string `json:"artist"`
	ArtworkURL  string `json:"artworkUrl,omitempty"`
	DurationSec *int   `json:"durationSec,omitempty"`
}

type ArtistSeed struct {
	Name   string `json:"name"`
	Weight int    `json:"weight"`
}

type Profile struct {
	ID        string       `json:"id"`
	Name      string       `json:"name"`
	Tracks    []TrackSeed  `json:"tracks"`
	Artists   []ArtistSeed `json:"artists"`
	UpdatedAt int64        `json:"updatedAt"`
}

type Room struct {
	Code      string   `json:"code"`
	Status    string   `json:"status"` // "waiting" | "ready"
	ProfileA  Profile  `json:"profileA"`
	ProfileB  *Profile `json:"profileB,omitempty"`
	CreatedAt int64    `json:"createdAt"`
	UpdatedAt int64    `json:"updatedAt"`
}

type Store struct {
	mu       sync.RWMutex
	rooms    map[string]*Room
	filePath string
}

func NewStore() *Store {
	fp := filepath.Join(os.TempDir(), "zen_blends_v1.json")
	s := &Store{
		rooms:    make(map[string]*Room),
		filePath: fp,
	}
	s.loadFromDisk()
	return s
}

func sanitizeProfile(p Profile) (Profile, error) {
	p.ID = strings.TrimSpace(p.ID)
	if p.ID == "" {
		p.ID = "u_anon"
	}
	p.Name = strings.TrimSpace(p.Name)
	if p.Name == "" {
		p.Name = "Listener"
	}
	if len(p.Name) > 48 {
		p.Name = p.Name[:48]
	}
	if len(p.Tracks) == 0 {
		return p, ErrInvalidProfile
	}
	if len(p.Tracks) > 25 {
		p.Tracks = p.Tracks[:25]
	}
	if len(p.Artists) > 15 {
		p.Artists = p.Artists[:15]
	}
	if p.UpdatedAt <= 0 {
		p.UpdatedAt = clock.NowMs()
	}
	return p, nil
}

func (s *Store) Create(rawProfile Profile) (*Room, error) {
	profile, err := sanitizeProfile(rawProfile)
	if err != nil {
		return nil, err
	}

	s.mu.Lock()
	defer s.mu.Unlock()

	s.pruneLocked()
	var code string
	for i := 0; i < 16; i++ {
		c := codes.NewCode()
		if _, exists := s.rooms[c]; !exists {
			code = c
			break
		}
	}
	if code == "" {
		code = codes.NewCode()
	}

	now := clock.NowMs()
	room := &Room{
		Code:      code,
		Status:    "waiting",
		ProfileA:  profile,
		CreatedAt: now,
		UpdatedAt: now,
	}
	s.rooms[code] = room
	s.saveLocked()
	return cloneRoom(room), nil
}

func (s *Store) Get(code string) (*Room, bool) {
	norm := codes.Normalise(code)
	s.mu.RLock()
	defer s.mu.RUnlock()

	room, ok := s.rooms[norm]
	if !ok {
		return nil, false
	}
	return cloneRoom(room), true
}

func (s *Store) Join(code string, rawProfile Profile) (*Room, error) {
	profile, err := sanitizeProfile(rawProfile)
	if err != nil {
		return nil, err
	}
	norm := codes.Normalise(code)

	s.mu.Lock()
	defer s.mu.Unlock()

	room, ok := s.rooms[norm]
	if !ok {
		return nil, ErrNotFound
	}

	now := clock.NowMs()
	if room.ProfileA.ID == profile.ID {
		room.ProfileA = profile
	} else {
		cp := profile
		room.ProfileB = &cp
		room.Status = "ready"
	}
	room.UpdatedAt = now
	s.saveLocked()
	return cloneRoom(room), nil
}

func (s *Store) Refresh(code string, rawProfile Profile) (*Room, error) {
	profile, err := sanitizeProfile(rawProfile)
	if err != nil {
		return nil, err
	}
	norm := codes.Normalise(code)

	s.mu.Lock()
	defer s.mu.Unlock()

	room, ok := s.rooms[norm]
	if !ok {
		return nil, ErrNotFound
	}

	now := clock.NowMs()
	if room.ProfileA.ID == profile.ID {
		room.ProfileA = profile
	} else if room.ProfileB != nil && room.ProfileB.ID == profile.ID {
		cp := profile
		room.ProfileB = &cp
		room.Status = "ready"
	} else if room.ProfileB == nil {
		cp := profile
		room.ProfileB = &cp
		room.Status = "ready"
	} else {
		cp := profile
		room.ProfileB = &cp
		room.Status = "ready"
	}
	room.UpdatedAt = now
	s.saveLocked()
	return cloneRoom(room), nil
}

func (s *Store) pruneLocked() {
	cutoff := clock.NowMs() - roomTTLMs
	for k, r := range s.rooms {
		if r.UpdatedAt < cutoff {
			delete(s.rooms, k)
		}
	}
}

func (s *Store) saveLocked() {
	if s.filePath == "" {
		return
	}
	data, err := json.Marshal(s.rooms)
	if err != nil {
		return
	}
	tmp := s.filePath + ".tmp"
	if err := os.WriteFile(tmp, data, 0o600); err == nil {
		_ = os.Rename(tmp, s.filePath)
	}
}

func (s *Store) loadFromDisk() {
	if s.filePath == "" {
		return
	}
	data, err := os.ReadFile(s.filePath)
	if err != nil {
		return
	}
	var loaded map[string]*Room
	if err := json.Unmarshal(data, &loaded); err == nil && loaded != nil {
		s.rooms = loaded
		s.pruneLocked()
	}
}

func cloneRoom(r *Room) *Room {
	cp := *r
	if r.ProfileB != nil {
		b := *r.ProfileB
		cp.ProfileB = &b
	}
	return &cp
}
