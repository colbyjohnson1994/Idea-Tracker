package main

import (
	"context"
	"encoding/json"
	"fmt"
	"net/http"
	"strings"
)

// Repo is one GitHub repository entry, matching the JSON shape in SPEC.md.
type Repo struct {
	FullName    string `json:"full_name"`
	Name        string `json:"name"`
	Private     bool   `json:"private"`
	Description string `json:"description"`
	UpdatedAt   string `json:"updated_at"`
}

// repoJSON mirrors one GitHub API repo entry; description is nullable there.
type repoJSON struct {
	FullName    string  `json:"full_name"`
	Name        string  `json:"name"`
	Private     bool    `json:"private"`
	Description *string `json:"description"`
	UpdatedAt   string  `json:"updated_at"`
}

// maxRepoPages caps pagination of GET /user/repos (SPEC.md: up to 5 pages).
const maxRepoPages = 5

// FetchRepos calls GitHub GET /user/repos?per_page=100&sort=updated&type=all
// with the caller's PAT, following the Link header up to maxRepoPages pages.
// The token is used per-request only and never stored.
func FetchRepos(ctx context.Context, token string) ([]Repo, error) {
	url := "https://api.github.com/user/repos?per_page=100&sort=updated&type=all"
	repos := []Repo{}

	for page := 0; page < maxRepoPages && url != ""; page++ {
		req, err := http.NewRequestWithContext(ctx, http.MethodGet, url, nil)
		if err != nil {
			return nil, err
		}
		req.Header.Set("Authorization", "token "+token)
		req.Header.Set("Accept", "application/vnd.github+json")
		req.Header.Set("User-Agent", "IdeaVault-backend")

		resp, err := http.DefaultClient.Do(req)
		if err != nil {
			return nil, err
		}

		if resp.StatusCode != http.StatusOK {
			resp.Body.Close()
			return nil, fmt.Errorf("github api returned status %d", resp.StatusCode)
		}

		var pageRepos []repoJSON
		err = json.NewDecoder(resp.Body).Decode(&pageRepos)
		resp.Body.Close()
		if err != nil {
			return nil, fmt.Errorf("decoding github response: %w", err)
		}
		for _, pr := range pageRepos {
			r := Repo{
				FullName: pr.FullName,
				Name:     pr.Name,
				Private:  pr.Private,
				UpdatedAt: pr.UpdatedAt,
			}
			if pr.Description != nil {
				r.Description = *pr.Description
			}
			repos = append(repos, r)
		}

		url = nextLink(resp.Header.Get("Link"))
	}
	return repos, nil
}

// nextLink extracts the URL of the rel="next" entry from a Link header,
// or "" when there is none.
func nextLink(link string) string {
	for _, part := range strings.Split(link, ",") {
		fields := strings.Split(part, ";")
		if len(fields) < 2 {
			continue
		}
		u := strings.Trim(strings.TrimSpace(fields[0]), "<>")
		rel := strings.TrimSpace(fields[1])
		if rel == `rel="next"` && u != "" {
			return u
		}
	}
	return ""
}
