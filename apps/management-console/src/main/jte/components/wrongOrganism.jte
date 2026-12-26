<%-- "Wrong organism?" under a rank page's photo, for a viewer who may move it: opens the page that moves the photo to
     the organism it shows. The rank and name are the photo's own: the rank it is on now. JDK types only, so every
     console module can compile it. --%>
@param Boolean movable
@param String photo
@param String domain
@param String rank
@param String name
@if(movable)
    <a class="wrong-organism" href="/rank-photos/${photo}/move?domain=${domain}&amp;rank=${rank}&amp;name=${name}">Wrong organism?</a>
@endif
